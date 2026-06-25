/*
 * Copyright (C) 2021 The Android Open Source Project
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

package android.platform.helpers;

import android.app.Instrumentation;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.UserHandle;
import android.platform.helpers.ScrollUtility.ScrollActions;
import android.platform.helpers.ScrollUtility.ScrollDirection;
import android.platform.spectatio.utils.SpectatioUiUtil;
import android.util.Log;

import androidx.test.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiObject2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Setting Helper class for Android Auto platform functional tests */
public class SettingHelperImpl extends AbstractStandardAppHelper implements IAutoSettingHelper {
    private static final String LOG_TAG = SettingHelperImpl.class.getSimpleName();

    private static final String SCREEN_BRIGHTNESS = "screen_brightness";

    private static final String MEDIA_VOLUME = "volume_music_bus";
    private static final String DEVICE_VOLUME = "volume_voice_bus";
    private static final int WAIT_MS = 20000;

    private static final int SWITCH_TOGGLE_WAIT = 5000;

    private ScrollUtility mScrollUtility;

    private HelperAccessor<IAutoUISettingsHelper> mSettingUIHelper =
            new HelperAccessor<>(IAutoUISettingsHelper.class);
    private ScrollActions mScrollAction;
    private BySelector mBackwardButtonSelector;
    private BySelector mForwardButtonSelector;
    private BySelector mScrollableElementSelector;
    private ScrollDirection mScrollDirection;
    private final SeekUtility mSeekUtility;
    private Context mContext;
    private boolean mUseCommandToOpenSettings = true;

    public SettingHelperImpl(Instrumentation instr) {
        super(instr);
        mContext = InstrumentationRegistry.getContext();
        mUseCommandToOpenSettings =
                Boolean.parseBoolean(
                        InstrumentationRegistry.getArguments()
                                .getString("use_command_to_open_settings", "true"));
        mScrollUtility = ScrollUtility.getInstance(getSpectatioUiUtil());
        mScrollAction =
                ScrollActions.valueOf(
                        getActionFromConfig(AutomotiveConfigConstants.SETTINGS_SCROLL_ACTION));
        mBackwardButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SETTINGS_SCROLL_BACKWARD_BUTTON);
        mForwardButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SETTINGS_SCROLL_FORWARD_BUTTON);
        mScrollableElementSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SETTINGS_SCROLL_ELEMENT);
        mScrollDirection =
                ScrollDirection.valueOf(
                        getActionFromConfig(AutomotiveConfigConstants.SETTINGS_SCROLL_DIRECTION));
        mSeekUtility = SeekUtility.getInstance(getSpectatioUiUtil());
    }

    /** {@inheritDoc} */
    @Override
    public void open() {
        if (mUseCommandToOpenSettings) {
            Log.i(LOG_TAG, "Using Command to open Settings.");
            openFullSettings();
        } else {
            Log.i(LOG_TAG, "Using Intent to open Settings.");
            openSettingsIntent();
        }
    }

    /** {@inheritDoc} */
    @Override
    public String getPackage() {
        return getPackageFromConfig(AutomotiveConfigConstants.SETTINGS_PACKAGE);
    }

    @Override
    public void dismissInitialDialogs() {
        // Nothing to dismiss
    }

    /** {@inheritDoc} */
    @Override
    public void stopSettingsApplication() {
        getSpectatioUiUtil()
                .executeShellCommand(
                        getCommandFromConfig(AutomotiveConfigConstants.STOP_SETTING_APP_COMMAND));
    }

    /** {@inheritDoc} */
    @Override
    public String getLauncherName() {
        return "Settings";
    }

    /** {@inheritDoc} */
    @Override
    public void exit() {
        getSpectatioUiUtil().pressHome();
        getSpectatioUiUtil().wait1Second();
    }

    /** {@inheritDoc} */
    @Override
    public void openSetting(String setting) {
        executeWorkflow(setting);
        getSpectatioUiUtil().waitForIdle();
    }

    /** {@inheritDoc} */
    @Override
    public void openSettingWithName(String settingName) {
        BySelector selector = By.text(settingName);
        UiObject2 object =
                mScrollUtility.scrollAndFindUiObject(
                        mScrollAction,
                        mScrollDirection,
                        mForwardButtonSelector,
                        mBackwardButtonSelector,
                        mScrollableElementSelector,
                        selector,
                        String.format("Scroll on system setting to find %s", selector));

        getSpectatioUiUtil()
                .validateUiObject(
                        object,
                        String.format("Unable to find UI Element %s.", selector.toString()));

        getSpectatioUiUtil().clickAndWait(object);
    }

    @Override
    public String getPageTitleText() {
        UiObject2 pageToolbarTitle = getPageTitle();
        return pageToolbarTitle.getText();
    }

    /** {@inheritDoc} */
    @Override
    public void openFullSettings() {
        getSpectatioUiUtil()
                .executeShellCommand(
                        getCommandFromConfig(AutomotiveConfigConstants.OPEN_SETTINGS_COMMAND));
    }

    private void openSettingsIntent() {
        // Launch the application as normal.
        String pkg = getPackage();
        Log.i(LOG_TAG, String.format("Sending command to launch app: %s", pkg));
        mInstrumentation
                .getContext()
                .startActivityAsUser(
                        getOpenAppIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        UserHandle.CURRENT);
    }

    /** {@inheritDoc} */
    @Override
    public void openLanguagesInputForRTL(boolean isRtl) {
        UiObject2 languagesInputMenu;
        if (isRtl) {
            languagesInputMenu =
                    getMenu(
                            getUiElementFromConfig(
                                    AutomotiveConfigConstants.LANGUAGES_AND_INPUT_MENU_RTL));
        } else {
            languagesInputMenu =
                    getMenu(
                            getUiElementFromConfig(
                                    AutomotiveConfigConstants.LANGUAGES_AND_INPUT_MENU));
        }

        getSpectatioUiUtil()
                .validateUiObject(
                        languagesInputMenu,
                        String.format("Unable to find UI Element for language input menu"));
        getSpectatioUiUtil().clickAndWait(languagesInputMenu);
    }

    /** {@inheritDoc} */
    @Override
    public void openLanguageMenuForRTL(boolean isRtl) {
        UiObject2 languageMenu;
        if (isRtl) {
            languageMenu =
                    getMenu(getUiElementFromConfig(AutomotiveConfigConstants.LANGUAGES_MENU_RTL));
        } else {
            languageMenu =
                    getMenu(getUiElementFromConfig(AutomotiveConfigConstants.LANGUAGES_MENU));
        }

        getSpectatioUiUtil()
                .validateUiObject(
                        languageMenu, String.format("Unable to find UI Element for language menu"));
        getSpectatioUiUtil().clickAndWait(languageMenu);
    }

    /** {@inheritDoc} */
    @Override
    public void setLanguage(String language, String subLanguage) {
        selectLanguageOption(language);
        if (!subLanguage.isEmpty()) selectLanguageOption(subLanguage);
    }

    private UiObject2 getMenu(BySelector selector) {
        UiObject2 object =
                mScrollUtility.scrollAndFindUiObject(
                        mScrollAction,
                        mScrollDirection,
                        mForwardButtonSelector,
                        mBackwardButtonSelector,
                        mScrollableElementSelector,
                        selector,
                        String.format("Scroll on system setting to find %s", selector));

        getSpectatioUiUtil()
                .validateUiObject(
                        object,
                        String.format("Unable to find UI Element %s.", selector.toString()));
        return object;
    }

    /** {@inheritDoc} */
    @Override
    public void turnOnOffWifi(boolean onOff) {
        boolean isOn = isWifiOn();
        if (isOn != onOff) {
            BySelector enableOptionSelector =
                    getUiElementFromConfig(AutomotiveConfigConstants.TOGGLE_WIFI);
            UiObject2 enableOption = getSpectatioUiUtil().findUiObject(enableOptionSelector);
            getSpectatioUiUtil()
                    .validateUiObject(enableOption, AutomotiveConfigConstants.TOGGLE_WIFI);
            getSpectatioUiUtil().clickAndWait(enableOption, SWITCH_TOGGLE_WAIT);
        } else {
            throw new RuntimeException("Wi-Fi enabled state is already " + (onOff ? "on" : "off"));
        }
    }
    /** {@inheritDoc} */
    @Override
    public boolean isWifiOn() {
        WifiManager wifi = (WifiManager) this.mContext.getSystemService(Context.WIFI_SERVICE);
        return wifi.isWifiEnabled();
    }

    /** {@inheritDoc} */
    @Override
    public void turnOnOffHotspot(boolean onOff) {
        boolean isOn = isHotspotOn();
        if (isOn != onOff) {
            BySelector enableOptionSelector =
                    getUiElementFromConfig(AutomotiveConfigConstants.TOGGLE_HOTSPOT);
            UiObject2 enableOption = getSpectatioUiUtil().findUiObject(enableOptionSelector);
            getSpectatioUiUtil()
                    .validateUiObject(enableOption, AutomotiveConfigConstants.TOGGLE_HOTSPOT);
            getSpectatioUiUtil().clickAndWait(enableOption, SWITCH_TOGGLE_WAIT);
        } else {
            throw new RuntimeException(
                    "Hotspot enabled state is already " + (onOff ? "on" : "off"));
        }
    }

    /** {@inheritDoc} */
    @Override
    public void toggleHotspot() {
        BySelector enableOptionSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.TOGGLE_HOTSPOT);
        UiObject2 enableOption = getSpectatioUiUtil().findUiObject(enableOptionSelector);
        getSpectatioUiUtil()
                .validateUiObject(enableOption, AutomotiveConfigConstants.TOGGLE_HOTSPOT);
        getSpectatioUiUtil().clickAndWait(enableOption, SWITCH_TOGGLE_WAIT);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isHotspotOn() {
        return !(getSpectatioUiUtil().hasUiElement("Off"));
    }

    /** {@inheritDoc} */
    @Override
    public void turnOnOffBluetooth(boolean onOff) {
        boolean isOn = isBluetoothOn();
        if (isOn != onOff) {
            BySelector enableOptionSelector =
                    getUiElementFromConfig(AutomotiveConfigConstants.TOGGLE_BLUETOOTH);
            UiObject2 enableOption = getSpectatioUiUtil().findUiObject(enableOptionSelector);
            getSpectatioUiUtil()
                    .validateUiObject(enableOption, AutomotiveConfigConstants.TOGGLE_BLUETOOTH);
            getSpectatioUiUtil().clickAndWait(enableOption, SWITCH_TOGGLE_WAIT);
        } else {
            throw new RuntimeException(
                    "Bluetooth enabled state is already " + (onOff ? "on" : "off"));
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean isBluetoothOn() {
        BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
        return ba.isEnabled();
    }

    /** {@inheritDoc} */
    @Override
    public boolean scrollBackward() {
        return mScrollUtility.scrollBackward(
                mScrollAction,
                mScrollDirection,
                mBackwardButtonSelector,
                mScrollableElementSelector,
                String.format("Scroll backward on the settings menu page"));
    }

    /** {@inheritDoc} */
    @Override
    public boolean scrollForward() {
        return mScrollUtility.scrollForward(
                mScrollAction,
                mScrollDirection,
                mForwardButtonSelector,
                mScrollableElementSelector,
                String.format("Scroll forward on the settings menu page"));
    }

    /** {@inheritDoc} */
    @Override
    public void searchAndSelect(String item) {
        searchAndSelect(item, 0);
    }

    /** {@inheritDoc} */
    @Override
    public void searchAndSelect(String item, int selectedIndex) {
        BySelector searchButtonSelector = getUiElementFromConfig(AutomotiveConfigConstants.SEARCH);
        UiObject2 searchButton = getSpectatioUiUtil().findUiObject(searchButtonSelector);
        getSpectatioUiUtil().validateUiObject(searchButton, AutomotiveConfigConstants.SEARCH);
        getSpectatioUiUtil().clickAndWait(searchButton);
        getSpectatioUiUtil().waitForIdle();

        BySelector searchBoxSelector = getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_BOX);
        UiObject2 searchBox = getSpectatioUiUtil().findUiObject(searchBoxSelector);
        getSpectatioUiUtil().validateUiObject(searchBox, AutomotiveConfigConstants.SEARCH_BOX);
        searchBox.setText(item);

        BySelector searchResultsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_RESULTS);
        getSpectatioUiUtil().waitForUiObject(searchResultsSelector, WAIT_MS);
        UiObject2 searchResults = getSpectatioUiUtil().findUiObject(searchResultsSelector);

        getSpectatioUiUtil()
                .validateUiObject(searchResults, AutomotiveConfigConstants.SEARCH_RESULTS);
        int numberOfResults = searchResults.getChildren().get(0).getChildren().size();
        if (numberOfResults == 0) {
            throw new RuntimeException("No results found");
        }
        getSpectatioUiUtil()
                .clickAndWait(searchResults.getChildren().get(0).getChildren().get(selectedIndex));
        getSpectatioUiUtil().waitForIdle();

        BySelector objectSelector = By.textContains(item);
        getSpectatioUiUtil().waitForUiObject(objectSelector, WAIT_MS);
        UiObject2 object = getSpectatioUiUtil().findUiObject(objectSelector);
        getSpectatioUiUtil().validateUiObject(object, AutomotiveConfigConstants.SEARCH_RESULTS);
        getSpectatioUiUtil()
                .validateUiObject(
                        object, String.format("Opened page does not contain searched item"));
    }

    @Override
    public void settingSearchEmptyDefault() {
        executeWorkflow(AutomotiveConfigConstants.SETTING_SEARCH_EMPTY_DEFAULT_WORKFLOW);
    }

    /** {@inheritDoc} */
    @Override
    public void searchSettings(String item) {
        BySelector searchButtonSelector = getUiElementFromConfig(AutomotiveConfigConstants.SEARCH);
        UiObject2 searchButton = getSpectatioUiUtil().findUiObject(searchButtonSelector);
        getSpectatioUiUtil().validateUiObject(searchButton, AutomotiveConfigConstants.SEARCH);
        getSpectatioUiUtil().clickAndWait(searchButton);
        getSpectatioUiUtil().waitForIdle();

        BySelector searchBoxSelector = getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_BOX);
        UiObject2 searchBox = getSpectatioUiUtil().findUiObject(searchBoxSelector);
        getSpectatioUiUtil().validateUiObject(searchBox, AutomotiveConfigConstants.SEARCH_BOX);
        searchBox.setText(item);
        BySelector searchResultsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_RESULTS_TITLE);
        getSpectatioUiUtil().waitForUiObject(searchResultsSelector);
    }

    /** {@inheritDoc} */
    @Override
    public void hideSoftKeyboard() {
        BySelector softKeyboardHideButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SOFT_KEYBOARD_HIDE_BUTTON);
        if (getSpectatioUiUtil().hasUiElement(softKeyboardHideButtonSelector)) {
            UiObject2 softKeyboardHideButtonObject =
                    getSpectatioUiUtil().findUiObject(softKeyboardHideButtonSelector);
            getSpectatioUiUtil().clickAndWait(softKeyboardHideButtonObject);
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean isAllSettingsDisplayed(String setting) {
        boolean flag = true;
        BySelector searchResultsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_RESULTS_TITLE);
        List<UiObject2> searchResultsList =
                getSpectatioUiUtil().findUiObjects(searchResultsSelector);
        for (UiObject2 object : searchResultsList) {
            String title = object.getText().toLowerCase(Locale.ENGLISH);
            if (!title.contains(setting)) flag = false;
        }
        return flag;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isNumberOfResultsDisplayed(int count) {
        BySelector searchResultsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_RESULTS_TITLE);
        List<UiObject2> searchResultsList =
                getSpectatioUiUtil().findUiObjects(searchResultsSelector);
        return count == searchResultsList.size();
    }

    /** {@inheritDoc} */
    @Override
    public boolean isValidPageTitle(String item) {
        UiObject2 pageTitle = getPageTitle();
        return pageTitle.getText().contains(item);
    }

    private UiObject2 getPageTitle() {
        getSpectatioUiUtil().wait5Seconds();
        BySelector[] selectors =
                new BySelector[] {
                    getUiElementFromConfig(AutomotiveConfigConstants.PAGE_TITLE),
                    getUiElementFromConfig(AutomotiveConfigConstants.PERMISSIONS_PAGE_TITLE)
                };

        for (BySelector selector : selectors) {
            List<UiObject2> pageTitles = getSpectatioUiUtil().findUiObjects(selector);
            if (pageTitles != null && pageTitles.size() > 0) {
                return pageTitles.get(pageTitles.size() - 1);
            }
        }
        throw new RuntimeException("Unable to find page title");
    }

    @Override
    public String getSettingsPageTitleText() {
        getSpectatioUiUtil().wait5Seconds();
        BySelector selector = getUiElementFromConfig(AutomotiveConfigConstants.PAGE_TITLE);
        List<UiObject2> pageTitles = getSpectatioUiUtil().findUiObjects(selector);
        List<String> pageTitlesText = new ArrayList<String>();
        for (UiObject2 pageTitle : pageTitles) {
            pageTitlesText.add(pageTitle.getText());
        }
        pageTitlesText.remove("Settings");
        return pageTitlesText.get(0);
    }

    /** {@inheritDoc} */
    @Override
    public void goBackToSettingsScreen() {
        // count is used to avoid infinite loop in case someone invokes
        // after exiting settings application
        int count = 5;
        BySelector titleText =
                getUiElementFromConfig(AutomotiveConfigConstants.SETTINGS_TITLE_TEXT);
        while (count > 0
                && isAppInForeground()
                && getSpectatioUiUtil().findUiObjects(titleText) == null) {
            pressSettingsBackNavIcon();
            getSpectatioUiUtil().wait5Seconds(); // to avoid stale object error
            count--;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void pressSettingsBackNavIcon() {
        UiObject2 navIcon =
                getSpectatioUiUtil()
                        .findUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.SETTINGS_BACK_NAV_ICON));
        if (navIcon == null) {
            // if there is no nav button, use device back for confirmation dialog case
            getSpectatioUiUtil().pressBack();
            return;
        }
        getSpectatioUiUtil().clickAndWait(navIcon);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isSettingsBackNavIconDisplayed() {
        BySelector settingbackBtn =
                getUiElementFromConfig(AutomotiveConfigConstants.SETTINGS_BACK_NAV_ICON);
        getSpectatioUiUtil().waitForUiObject(settingbackBtn);
        return getSpectatioUiUtil().hasUiElement(settingbackBtn);
    }

    /** {@inheritDoc} */
    @Override
    public void openMenuWith(String... menuOptions) {
        // Scroll and Find Subsettings
        for (String menu : menuOptions) {
            Pattern menuPattern = Pattern.compile(menu, Pattern.CASE_INSENSITIVE);
            BySelector selector = By.text(menuPattern);

            ScrollActions scrollAction =
                    ScrollActions.valueOf(
                            getActionFromConfig(
                                    AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_ACTION));

            BySelector forwardButtonSelector =
                    getUiElementFromConfig(
                            AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_FORWARD_BUTTON);
            BySelector backwardButtonSelector =
                    getUiElementFromConfig(
                            AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_BACKWARD_BUTTON);

            BySelector scrollableElementSelector =
                    getUiElementFromConfig(
                            AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_ELEMENT);
            ScrollDirection scrollDirection =
                    ScrollDirection.valueOf(
                            getActionFromConfig(
                                    AutomotiveConfigConstants
                                            .SETTINGS_SUB_SETTING_SCROLL_DIRECTION));

            UiObject2 object =
                    mScrollUtility.scrollAndFindUiObject(
                            scrollAction,
                            scrollDirection,
                            forwardButtonSelector,
                            backwardButtonSelector,
                            scrollableElementSelector,
                            selector,
                            String.format("Scroll on setting to find subssetting %s", selector));

            getSpectatioUiUtil()
                    .validateUiObject(
                            object,
                            String.format("Unable to find UI Element %s.", selector.toString()));
            getSpectatioUiUtil().clickAndWait(object);
            getSpectatioUiUtil().waitForIdle();
        }
    }

    private void selectLanguageOption(String langOption) {
        // Scroll and Find given Language name
        BySelector selector = By.textContains(langOption);

        ScrollActions scrollAction =
                ScrollActions.valueOf(
                        getActionFromConfig(
                                AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_ACTION));

        BySelector forwardButtonSelector =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_FORWARD_BUTTON);
        BySelector backwardButtonSelector =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_BACKWARD_BUTTON);

        BySelector scrollableElementSelector =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_ELEMENT);
        ScrollDirection scrollDirection =
                ScrollDirection.valueOf(
                        getActionFromConfig(
                                AutomotiveConfigConstants.SETTINGS_SUB_SETTING_SCROLL_DIRECTION));

        UiObject2 object =
                mScrollUtility.scrollAndFindUiObject(
                        scrollAction,
                        scrollDirection,
                        forwardButtonSelector,
                        backwardButtonSelector,
                        scrollableElementSelector,
                        selector,
                        String.format("Scroll on setting to find subssetting %s", selector));

        getSpectatioUiUtil()
                .validateUiObject(
                        object,
                        String.format("Unable to find UI Element %s.", selector.toString()));
        getSpectatioUiUtil().clickAndWait(object);
        getSpectatioUiUtil().waitForIdle();
    }

    /** {@inheritDoc} */
    @Override
    public int getValue(String setting) {
        String cmd = String.format("settings get system %s", setting);
        String value = getSpectatioUiUtil().executeShellCommand(cmd);
        return Integer.parseInt(value.replaceAll("\\s", ""));
    }

    /** {@inheritDoc} */
    @Override
    public void setValue(String setting, int value) {
        String cmd = String.format(Locale.US, "settings put system %s %d", setting, value);
        getSpectatioUiUtil().executeShellCommand(cmd);
    }

    /** {@inheritDoc} */
    @Override
    public boolean checkMenuExists(String setting) {
        return getSpectatioUiUtil()
                .waitForText(setting, WAIT_MS, SpectatioUiUtil.TextMatchType.EXACT);
    }

    /** {@inheritDoc} */
    @Override
    public boolean scrollAndCheckMenuExists(String setting) {
        return mSettingUIHelper.get().hasUIElement(setting);
    }

    /**
     * TODO - Keeping the below empty functions for now, to avoid the compilation error in Vendor it
     * will be removed after vendor clean up (b/266450258)
     */

    /** {@inheritDoc} */
    @Override
    public UiObject2 findSettingMenu(String setting) {
        UiObject2 menuObject = null;
        return menuObject;
    }

    @Override
    public void findSettingMenuAndClick(String setting) {}

    @Override
    public int setBrightness(double targetPercentage) {
        mSeekUtility.registerSeekBar(
                SCREEN_BRIGHTNESS,
                AutomotiveConfigConstants.BRIGHTNESS_SEEKBAR,
                SeekUtility.SeekLayout.HORIZONTAL,
                () -> getValue(SCREEN_BRIGHTNESS));
        return mSeekUtility.seek(SCREEN_BRIGHTNESS, targetPercentage);
    }

    @Override
    public int setSoundLevel(double level) {
        mSeekUtility.registerSeekBar(
                DEVICE_VOLUME,
                AutomotiveConfigConstants.SOUND_SEEKBAR,
                SeekUtility.SeekLayout.HORIZONTAL,
                () -> getValue(DEVICE_VOLUME));
        return mSeekUtility.seek(DEVICE_VOLUME, level);
    }

    @Override
    public int setMediaSoundLevelLow() {
        mSeekUtility.registerSeekBar(
                MEDIA_VOLUME,
                AutomotiveConfigConstants.MEDIA_SOUND_SEEKBAR,
                SeekUtility.SeekLayout.HORIZONTAL,
                () -> getValue(MEDIA_VOLUME));
        return mSeekUtility.seek(MEDIA_VOLUME, 0.1);
    }

    @Override
    public int setMediaSoundLevelHigh() {
        mSeekUtility.registerSeekBar(
                MEDIA_VOLUME,
                AutomotiveConfigConstants.MEDIA_SOUND_SEEKBAR,
                SeekUtility.SeekLayout.HORIZONTAL,
                () -> getValue(MEDIA_VOLUME));
        return mSeekUtility.seek(MEDIA_VOLUME, 0.7);
    }

    /**
     * Checks whether a setting menu is enabled or not. When not enabled, the menu item cannot be
     * clicked.
     */
    @Override
    public boolean isSettingMenuEnabled(String menu) {
        boolean isSettingMenuEnabled = false;
        return isSettingMenuEnabled;
    }

    private UiObject2 getMenu(String menu, int index) {
        UiObject2 menuButton = null;
        return menuButton;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isRecentAppDisplayedInLocationSettings(String app) {
        UiObject2 recentApp = getSpectatioUiUtil().findUiObject("Google Maps");
        getSpectatioUiUtil()
                .validateUiObject(recentApp, String.format("Recently accessed app - %s", app));
        UiObject2 recentAppsTime = recentApp.getParent();
        if (recentAppsTime.getChildren().size() < 2) {
            throw new RuntimeException("TimeStamp not displayed for Recently accessed app");
        }
        BySelector recentAppTimeStampSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.RECENT_APPS_TIMESTAMP);
        UiObject2 timestampObject =
                getSpectatioUiUtil()
                        .findUiObjectInGivenElement(recentAppsTime, recentAppTimeStampSelector);
        getSpectatioUiUtil().validateUiObject(timestampObject, String.format("timestamp object"));
        String timestamp = timestampObject.getText();
        String recentAppTimeStampTxt =
                getActionFromConfig(AutomotiveConfigConstants.RECENT_APPS_TIMESTAMP_TEXT);
        return timestamp.contains(recentAppTimeStampTxt);
    }
}
