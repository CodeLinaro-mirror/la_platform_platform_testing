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

import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.FileUtil;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ChromeDriverFetcher {
    private static final String KNOWN_GOOD_VERSIONS_URL =
            "https://googlechromelabs.github.io/chrome-for-testing/"
                    + "known-good-versions-with-downloads.json";
    private static final String DEFAULT_CHROMEDRIVER_URL =
            "https://storage.googleapis.com/chrome-for-testing-public/"
                    + "%s/linux64/chromedriver-linux64.zip";
    private static final String DEFAULT_VERSION = "120.0.6099.109";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 60000;
    private static final int DISCOVERY_CONNECT_TIMEOUT_MS = 3000;
    private static final int DISCOVERY_READ_TIMEOUT_MS = 5000;

    private static final java.util.Map<String, String> sResolvedUrlCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Fetches and provisions the appropriate ChromeDriver binary for the given device.
     *
     * @param device the test device to inspect for Chrome version
     * @return the provisioned {@link ChromeDriverResource} containing executable and temp dir
     */
    public static ChromeDriverResource fetchChromeDriver(ITestDevice device) {
        File tempDir = null;
        try {
            String chromeVersion = getChromeVersion(device);
            CLog.d("Detected DUT Chrome version: " + chromeVersion);

            tempDir = FileUtil.createTempDir("chromedriver_");

            File chromeDriverExe = new File(tempDir, "chromedriver");

            String downloadUrl = findMatchingDownloadUrl(chromeVersion);
            if (!downloadAndExtract(downloadUrl, chromeDriverExe)) {
                CLog.w(
                        "Download failed for resolved URL, attempting fallback version: "
                                + DEFAULT_VERSION);
                String fallbackUrl = String.format(DEFAULT_CHROMEDRIVER_URL, DEFAULT_VERSION);
                if (!downloadAndExtract(fallbackUrl, chromeDriverExe)) {
                    throw new RuntimeException("Unable to fetch ChromeDriver binary.");
                }
            }

            chromeDriverExe.setExecutable(true);
            return new ChromeDriverResource(chromeDriverExe, tempDir);
        } catch (Exception e) {
            if (tempDir != null) {
                FileUtil.recursiveDelete(tempDir);
            }
            CLog.e("Error fetching ChromeDriver: " + e.getMessage());
            throw new RuntimeException("Failed to provision ChromeDriver", e);
        }
    }

    private static String getChromeVersion(ITestDevice device) throws Exception {
        String output = device.executeShellCommand("dumpsys package com.android.chrome");
        Pattern p = Pattern.compile("versionName=([0-9.]+)");
        Matcher m = p.matcher(output);
        if (m.find()) {
            return m.group(1);
        }
        return DEFAULT_VERSION;
    }

    private static String findMatchingDownloadUrl(String dutVersion) {
        if (sResolvedUrlCache.containsKey(dutVersion)) {
            return sResolvedUrlCache.get(dutVersion);
        }
        try {
            URLConnection conn = new URL(KNOWN_GOOD_VERSIONS_URL).openConnection();
            conn.setConnectTimeout(DISCOVERY_CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(DISCOVERY_READ_TIMEOUT_MS);
            try (InputStreamReader reader =
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray versions = root.getAsJsonArray("versions");

                String closestUrl = null;
                String exactUrl = null;
                String closestVersionString = null;
                int minDiff = Integer.MAX_VALUE;

                String[] dutParts = dutVersion.split("\\.");
                int dutMajor = dutParts.length > 0 ? Integer.parseInt(dutParts[0]) : 0;
                int dutBuild = dutParts.length > 2 ? Integer.parseInt(dutParts[2]) : 0;

                for (JsonElement elem : versions) {
                    JsonObject vObj = elem.getAsJsonObject();
                    if (!vObj.has("version") || !vObj.has("downloads")) {
                        continue;
                    }
                    String ver = vObj.get("version").getAsString();
                    JsonObject downloads = vObj.getAsJsonObject("downloads");
                    if (!downloads.has("chromedriver")) {
                        continue;
                    }
                    JsonArray chromedrivers = downloads.getAsJsonArray("chromedriver");
                    String linuxUrl = null;
                    for (JsonElement cdElem : chromedrivers) {
                        JsonObject cdObj = cdElem.getAsJsonObject();
                        if ("linux64".equals(cdObj.get("platform").getAsString())) {
                            linuxUrl = cdObj.get("url").getAsString();
                            break;
                        }
                    }

                    if (linuxUrl == null) {
                        continue;
                    }

                    if (dutVersion.equals(ver)) {
                        exactUrl = linuxUrl;
                        break;
                    }

                    String[] verParts = ver.split("\\.");
                    int verMajor = verParts.length > 0 ? Integer.parseInt(verParts[0]) : 0;
                    int verBuild = verParts.length > 2 ? Integer.parseInt(verParts[2]) : 0;

                    if (verMajor == dutMajor) {
                        int diff = Math.abs(verBuild - dutBuild);
                        if (diff < minDiff) {
                            minDiff = diff;
                            closestUrl = linuxUrl;
                            closestVersionString = ver;
                        }
                    }
                }

                String resolvedUrl = null;
                if (exactUrl != null) {
                    CLog.d("Found exact matching ChromeDriver URL for version " + dutVersion);
                    resolvedUrl = exactUrl;
                } else if (closestUrl != null) {
                    CLog.w(
                            "Exact version "
                                    + dutVersion
                                    + " not found in known-good-versions. Using nearest matching"
                                    + " version: "
                                    + closestVersionString);
                    resolvedUrl = closestUrl;
                } else {
                    CLog.w(
                            "No matching major version found in known-good-versions for "
                                    + dutVersion
                                    + ". Falling back to default URL structure.");
                    resolvedUrl = String.format(DEFAULT_CHROMEDRIVER_URL, dutVersion);
                }
                sResolvedUrlCache.put(dutVersion, resolvedUrl);
                return resolvedUrl;
            }
        } catch (Exception e) {
            CLog.e(
                    "Failed to parse known-good-versions JSON: "
                            + e.getMessage()
                            + ". Falling back to direct URL format.");
            String fallback = String.format(DEFAULT_CHROMEDRIVER_URL, dutVersion);
            sResolvedUrlCache.put(dutVersion, fallback);
            return fallback;
        }
    }

    private static boolean downloadAndExtract(String urlString, File targetExe) {
        try {
            URLConnection conn = new URL(urlString).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            try (InputStream in = conn.getInputStream();
                    ZipInputStream zis = new ZipInputStream(in)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.getName().endsWith("/chromedriver")) {
                        Files.copy(zis, targetExe.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        return true;
                    }
                }
                return false;
            }
        } catch (Exception e) {
            CLog.w("Download failed for URL " + urlString + ": " + e.getMessage());
            return false;
        }
    }
}
