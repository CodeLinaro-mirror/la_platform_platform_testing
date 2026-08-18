/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.testing.unified;

import com.android.tradefed.log.LogUtil.CLog;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.devtools.Command;
import org.openqa.selenium.devtools.ConverterFunctions;
import org.openqa.selenium.devtools.HasDevTools;
import org.openqa.selenium.remote.Augmenter;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.Map;

public class WebUiHelper {
    private final WebDriver mDriver;
    private final WebDriverWait mDefaultWait;

    public WebUiHelper(WebDriver driver) {
        mDriver = driver;
        mDefaultWait = new WebDriverWait(driver, Duration.ofSeconds(15));
    }

    public WebDriver getDriver() {
        return mDriver;
    }

    private Object executeJsRaw(String script, Object... args) {
        return ((JavascriptExecutor) mDriver).executeScript(script, args);
    }

    /**
     * Navigates the browser to the specified URL.
     *
     * @param url the URL to navigate to
     */
    public void navigateTo(String url) {
        mDriver.get(url);
    }

    /** Tries to find and click common cookie consent or privacy banner buttons to dismiss them. */
    public void dismissCookieConsentBanners() {
        CLog.i("Attempting to detect and dismiss web cookie consent / privacy banners...");
        try {
            Boolean dismissed =
                    (Boolean)
                            executeJsRaw(
                                    "const targets = ['accept all', 'reject all', 'i agree', 'got"
                                        + " it', 'close']; const selectors = 'button,"
                                        + " [role=\"button\"], [role=\"link\"],"
                                        + " input[type=\"submit\"], input[type=\"button\"]'; for"
                                        + " (const el of document.querySelectorAll(selectors)) {  "
                                        + " if (el.offsetParent !== null && !el.disabled) {    "
                                        + " const txt = (el.textContent || el.value ||"
                                        + " '').trim().toLowerCase();     if (targets.some(t =>"
                                        + " txt.includes(t))) {       el.click();       return"
                                        + " true;     }   } } return false;");
            if (Boolean.TRUE.equals(dismissed)) {
                CLog.i("Cookie consent banner successfully dismissed via JS.");
            }
        } catch (Exception e) {
            CLog.w("Exception during cookie consent dismissal: " + e.getMessage());
        }
    }

    /**
     * Executes arbitrary JavaScript in the context of the currently selected frame or window.
     *
     * @param script the JavaScript code to execute
     * @param args the arguments to the script
     * @return the value returned by the script (if any)
     */
    public Object executeJavascript(String script, Object... args) {
        return executeJsRaw(script, args);
    }

    /**
     * Sends a Chrome DevTools Protocol command.
     *
     * @param command the CDP command name
     * @param parameters the command parameters
     * @return the result of the command
     */
    public Object sendCdpCommand(String command, Map<String, Object> parameters) {
        WebDriver augmented = new Augmenter().augment(mDriver);
        if (augmented instanceof HasDevTools) {
            return ((HasDevTools) augmented)
                    .getDevTools()
                    .send(
                            new Command<>(
                                    command,
                                    parameters,
                                    ConverterFunctions.map("result", Object.class)));
        }
        throw new UnsupportedOperationException("Underlying driver does not support DevTools.");
    }

    /**
     * Waits for an element to be clickable before returning it.
     *
     * @param locator the locator to find the element
     * @return the clickable WebElement
     */
    public WebElement waitForElementClickable(By locator) {
        return mDefaultWait.until(ExpectedConditions.elementToBeClickable(locator));
    }

    /**
     * Waits for an element to be visible before returning it.
     *
     * @param locator the locator to find the element
     * @return the visible WebElement
     */
    public WebElement waitForElementVisible(By locator) {
        return mDefaultWait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    /**
     * Waits for an element to be clickable and clicks it.
     *
     * @param locator the locator to find the element
     */
    public void clickElement(By locator) {
        waitForElementClickable(locator).click();
    }

    /**
     * Waits for an element to be visible and sends keys to it.
     *
     * @param locator the locator to find the element
     * @param keys the keys to send
     */
    public void sendKeys(By locator, CharSequence... keys) {
        waitForElementVisible(locator).sendKeys(keys);
    }

    /**
     * Verifies that the page title contains the expected text.
     *
     * @param expectedTitlePart the expected substring of the title
     */
    public void verifyPageTitle(String expectedTitlePart) {
        mDefaultWait.until(ExpectedConditions.titleContains(expectedTitlePart));
    }

    /**
     * Verifies that the element matched by the locator is not present or invisible.
     *
     * @param locator the locator to check
     */
    public void verifyElementNotPresent(By locator) {
        mDefaultWait.until(ExpectedConditions.invisibilityOfElementLocated(locator));
    }

    /**
     * Verifies that no common error overlays or blocking dialogs are present on the page.
     *
     * @throws IllegalStateException if an error overlay is detected
     */
    public void verifyNoErrorOverlays() {
        try {
            String foundText =
                    (String)
                            executeJsRaw(
                                    "const targets = ['No internet', 'Before you continue',"
                                            + " 'Accept all', 'Reject all'];"
                                            + " for (const el of document.querySelectorAll('*')) {"
                                            + "   if (el.offsetParent !== null && el.textContent) {"
                                            + "     const txt = el.textContent.trim();"
                                            + "     if (targets.some(t => txt.includes(t))) {"
                                            + "       return txt.substring(0, 100);"
                                            + "     }"
                                            + "   }"
                                            + " }"
                                            + " return null;");
            if (foundText != null) {
                throw new IllegalStateException(
                        "Browser is stuck on an unexpected error overlay/dialog or unhandled"
                                + " cookie banner: "
                                + foundText);
            }
        } catch (Exception e) {
            if (e instanceof IllegalStateException) {
                throw (IllegalStateException) e;
            }
        }
    }
}
