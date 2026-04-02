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

package com.android.sts.common;

import static com.android.tradefed.util.FileUtil.createNamedTempDir;
import static com.android.tradefed.util.FileUtil.recursiveDelete;

import com.android.tradefed.build.BuildRetrievalError;
import com.android.tradefed.build.FileDownloadCache;
import com.android.tradefed.build.FileDownloadCacheFactory;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.RunUtil;
import com.android.tradefed.util.TarUtil;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** Orchestrates the host-side Node.js environment setup and discovery for Frida 17+ compilation. */
class Nodejs {
    private static final String BASE_CACHE_DIR = "nodejs_cache";
    private static final String BIN_DIR_NAME = "bin";
    private static final String CUSTOM_SETUP_DIR_NAME = "custom_url_node_setup";
    private static final String MANUAL_SETUP_DIR_NAME = "manual_node_setup";
    private static final String MIN_NODE_VERSION_SUPPORTED = "22.17.1";
    private static final String NODEJS_DOWNLOAD_URL = "https://nodejs.org/dist/";
    private static final String NODE_EXECUTABLE_RELATIVE_PATH = "bin/node";
    private static String mCachedLtsVersion = null;

    // 60 seconds is chosen to accommodate typical LTS binary download times (~30MB)
    // over standard corporate network links with a 2x safety buffer.
    static final long NODE_SETUP_TIMEOUT_MS = 60 * 1000L;

    /** Regex pattern to validate Node.js version strings (e.g., "v22.17.1") */
    private static final Pattern NODE_VERSION_PATTERN = Pattern.compile("^v\\d+(\\.\\d+)*$");

    /** Placeholder used in manual instructions when the specific version is unknown. */
    private static final String VERSION_PLACEHOLDER = "<latest-lts-version>";

    // --- Command Arguments and Environment Keys ---
    private static final String NPM_INIT_COMMAND = "init";
    private static final String NPM_FORCE_YES_FLAG = "-y";
    private static final String VERSION_FLAG = "--version";
    private static final String ENV_PATH_KEY = "PATH";

    // --- Versioning Parsing Constants ---
    private static final String VERSION_PREFIX = "v";
    private static final String VERSION_DELIMITER_REGEX = "\\.";
    private static final int MAJOR_VERSION_INDEX = 0;
    private static final int MINOR_VERSION_INDEX = 1;
    private static final int PATCH_VERSION_INDEX = 2;
    private static final int DEFAULT_VERSION_COMPONENT = 0;

    // --- NPM and Compilation Constants ---
    private static final String NODE_BINARY_NAME = "node";
    private static final String TEMP_TAR_FILENAME = "node.tar.tmp";
    private static final String SYSTEM_TEMP_DIR = "/tmp";
    private static final String ENV_COMMAND = "env";
    private static final String NPM_BINARY_NAME = "npm";
    private static final String NPM_INSTALL_CMD = "install";
    private static final String SAVE_DEV_FLAG = "--save-dev";
    private static final String FRIDA_JAVA_BRIDGE_PKG = "frida-java-bridge";
    private static final String TYPES_FRIDA_GUM_PKG = "@types/frida-gum";
    private static final String FRIDA_COMPILE_PKG = "frida-compile";
    private static final String TYPES_NODE_PREFIX = "@types/node@~";
    private static final String PACKAGE_JSON_FILENAME = "package.json";
    private static final String TSCONFIG_JSON_FILENAME = "tsconfig.json";

    // --- JSON Keys and Values ---
    private static final String JSON_KEY_TYPE = "type";
    private static final String JSON_VAL_MODULE = "module";
    private static final String JSON_KEY_COMPILER_OPTIONS = "compilerOptions";
    private static final String JSON_KEY_NO_IMPLICIT_ANY = "noImplicitAny";
    private static final String JSON_KEY_USE_UNKNOWN_CATCH = "useUnknownInCatchVariables";
    private static final String JSON_KEY_STRICT_NULL_CHECKS = "strictNullChecks";

    // --- JSON Configuration Keys and Values ---
    private static final String JSON_KEY_LTS = "lts";
    private static final String JSON_KEY_VERSION = "version";

    // --- Compiler Command and Flags ---
    private static final String FRIDA_COMPILE_BIN = "./node_modules/.bin/frida-compile";
    private static final String COMPILE_FLAG_SOURCE_MAPS = "-S";
    private static final String COMPILE_FLAG_COMPRESS = "-c";
    private static final String COMPILE_FLAG_OUTPUT = "-o";

    // --- Script Compilation Constants ---
    static final String FILE_PREFIX = "frida_";
    private static final String TS_EXTENSION = ".ts";
    private static final String JS_FILE_PREFIX = "frida_compiled_";
    private static final String JS_EXTENSION = ".js";
    private static final String FRIDA_JAVA_BRIDGE_IMPORT =
            "import Java from \"frida-java-bridge\";\n";

    // --- Manual Setup Instruction Template ---
    @SuppressWarnings("StringConcatToTextBlock")
    private static final String MANUAL_SETUP_INSTRUCTIONS =
            "Node.js setup failed. Manual setup is required.\n"
                + "Follow the steps below to complete the setup:\n\n"
                + "1. Download the Node.js archive for the latest LTS version from:\n"
                + "{DOWNLOAD_URL}\n"
                + "Example command:\n"
                + "wget {ARCHIVE_URL}\n\n"
                + "2. Extract the archive to the following directory:\n"
                + "{EXTRACT_PATH}\n"
                + "Ensure that {EXTRACT_PATH} directory is empty\n"
                + "Example command:\n"
                + "mkdir -p {EXTRACT_PATH} && tar -xf node-{VERSION}-linux-x64.tar.xz -C"
                + " {EXTRACT_PATH}\n\n"
                + "3. Ensure that the extracted folder is named as follows:\n"
                + "{DIR_NAME}\n\n"
                + "Note: Incorrect directory structure or naming will result in setup failure.\n"
                + "Refer to the exception details below for troubleshooting.";

    private final File mNodeInstallDir;
    private final String mNodeBinaryVersion;
    private final IRunUtil mRunUtil;

    private abstract static class NodePaths {
        File mNodeDir;
        String mNodeVersion;
    }

    /** Source for a custom Node.js binary URL. */
    private static class CustomUrlNodeSource extends NodePaths {

        CustomUrlNodeSource(Path installPath, URL customUrl)
                throws URISyntaxException, IOException, BuildRetrievalError, JSONException {
            final File nodeInstallDir =
                    createNamedTempDir(installPath.resolve(CUSTOM_SETUP_DIR_NAME).toString());
            final File cacheDir = createNamedTempDir(BASE_CACHE_DIR);
            try {
                downloadAndExtractWithCache(customUrl.toURI(), nodeInstallDir, cacheDir);
                final String installedNodeVersion = getInstalledNodeVersion(nodeInstallDir);
                if (!installedNodeVersion.equals(fetchLatestLTSNodeVersion())) {
                    CLog.w(
                            "The provided custom Node.js version (%s) is not the latest LTS. "
                                    + "Proceeding with user-specified version.",
                            installedNodeVersion);
                }
                this.mNodeDir = nodeInstallDir;
                this.mNodeVersion = installedNodeVersion;
            } catch (URISyntaxException | IOException | BuildRetrievalError e) {
                recursiveDelete(nodeInstallDir);
                showManualSetupInstructionsForNode(installPath, null /* version */, e);
                throw e;
            } finally {
                recursiveDelete(cacheDir);
            }
        }
    }

    /** Source for a manually provided Node.js installation. */
    private static class ManualNodeSource extends NodePaths {
        ManualNodeSource(Path installPath) throws IOException {
            final File manualSetupBaseDir =
                    Paths.get(SYSTEM_TEMP_DIR, installPath.toString(), MANUAL_SETUP_DIR_NAME)
                            .toFile();

            if (!manualSetupBaseDir.exists() || !manualSetupBaseDir.isDirectory()) {
                throw new FileNotFoundException("Manual Node.js installation directory not found.");
            }
            final String installedNodeVersion = getInstalledNodeVersion(manualSetupBaseDir);
            if (meetsNodeVersionThreshold(installedNodeVersion) < 0) {
                throw new FileNotFoundException(
                        "Manual installation does not meet version threshold.");
            }
            CLog.w(
                    "Valid manual installation found directly at: "
                            + manualSetupBaseDir.getAbsolutePath());
            this.mNodeDir = manualSetupBaseDir;
            this.mNodeVersion = installedNodeVersion;
        }
    }

    /** Source for an existing Node.js installation matching the latest LTS version. */
    private static class ExistingNodeSource extends NodePaths {
        ExistingNodeSource(Path installPath) throws IOException {
            final File nodeDir = findExistingInstallation(installPath);
            if (nodeDir == null || !nodeDir.exists()) {
                throw new FileNotFoundException(
                        "Existing Node.js installation not found at: " + installPath);
            }
            this.mNodeDir = nodeDir;
            this.mNodeVersion = getInstalledNodeVersion(nodeDir);
        }
    }

    /** Source for downloading and setting up the latest LTS Node.js version. */
    private static class LatestLtsNodeSource extends NodePaths {
        LatestLtsNodeSource(Path installPath)
                throws IOException, BuildRetrievalError, JSONException, URISyntaxException {

            String latestLtsVersion = fetchLatestLTSNodeVersion();
            File nodeBinaryDir =
                    createNamedTempDir(installPath.resolve(latestLtsVersion).toString());
            File cacheDir = createNamedTempDir(BASE_CACHE_DIR);

            try {
                URI uri = getNodeBinaryUri(latestLtsVersion);
                downloadAndExtractWithCache(uri, nodeBinaryDir, cacheDir);

                this.mNodeDir = nodeBinaryDir;
                this.mNodeVersion = latestLtsVersion;

            } catch (IOException | BuildRetrievalError | URISyntaxException e) {
                if (nodeBinaryDir != null) {
                    recursiveDelete(nodeBinaryDir);
                }
                showManualSetupInstructionsForNode(installPath, latestLtsVersion, e);
                throw e;
            } finally {
                if (cacheDir != null) {
                    recursiveDelete(cacheDir);
                }
            }
        }
    }

    static class CompiledFridaScript implements AutoCloseable {
        private final File mTsFile;
        private final File mJsFile;

        CompiledFridaScript(File tsFile, File jsFile) {
            this.mTsFile = tsFile;
            this.mJsFile = jsFile;
        }

        File getJsFile() {
            return mJsFile;
        }

        @Override
        public void close() throws IOException {
            if (mTsFile != null) {
                Files.deleteIfExists(mTsFile.toPath());
            }
            if (mJsFile != null) {
                Files.deleteIfExists(mJsFile.toPath());
            }
        }
    }

    Nodejs(Path installPath, Optional<URL> customUrl)
            throws IOException, URISyntaxException, BuildRetrievalError, JSONException {
        final NodePaths paths = determineSource(installPath, customUrl);

        this.mNodeInstallDir = paths.mNodeDir;
        this.mNodeBinaryVersion = paths.mNodeVersion;

        // Install and validate node installation.
        this.mRunUtil = setupRunUtil(this.mNodeInstallDir, this.mNodeBinaryVersion);
        verifyNodeInstallation(this.mNodeInstallDir, this.mNodeBinaryVersion);
        prepareForCompilation();
    }

    /**
     * Installs necessary npm packages and configures JSON files for Frida compilation. This method
     * encapsulates the internal environment setup for the Frida toolchain.
     */
    private void prepareForCompilation() throws IOException, JSONException {
        // Fetch major LTS node version and install frida-compile, Java bridge, and TypeScript
        // definitions.
        final String majorNodeVersion = this.getMajorLTSNodeVersion();
        executeCommand(
                this.mRunUtil,
                NODE_SETUP_TIMEOUT_MS,
                ENV_COMMAND,
                NPM_BINARY_NAME,
                NPM_INSTALL_CMD,
                SAVE_DEV_FLAG,
                FRIDA_JAVA_BRIDGE_PKG,
                TYPES_FRIDA_GUM_PKG,
                FRIDA_COMPILE_PKG,
                TYPES_NODE_PREFIX + majorNodeVersion);

        // Configure package.json for ESM (ECMAScript Module) support.
        // Frida 17+ requires 'type': 'module' for modern script injection.
        final Path packageJsonPath = this.mNodeInstallDir.toPath().resolve(PACKAGE_JSON_FILENAME);
        final String jsonContent = Files.readString(packageJsonPath, StandardCharsets.UTF_8);
        final JSONObject packageJson =
                new JSONObject(jsonContent).put(JSON_KEY_TYPE, JSON_VAL_MODULE);
        Files.writeString(packageJsonPath, packageJson.toString());

        // Configure tsconfig.json to suppress strictness for compatibility with existing tests.
        // This ensures a smooth transition for legacy TypeScript/JavaScript scripts.
        final JSONObject compilerOptions =
                new JSONObject()
                        .put(JSON_KEY_NO_IMPLICIT_ANY, false)
                        .put(JSON_KEY_USE_UNKNOWN_CATCH, false)
                        .put(JSON_KEY_STRICT_NULL_CHECKS, false);
        final JSONObject tsConfig =
                new JSONObject().put(JSON_KEY_COMPILER_OPTIONS, compilerOptions);
        final Path tsConfigPath = this.mNodeInstallDir.toPath().resolve(TSCONFIG_JSON_FILENAME);
        Files.writeString(tsConfigPath, tsConfig.toString());
    }

    /**
     * Compiles a TypeScript source string into a standalone JavaScript agent.
     *
     * @param tsContent The raw TypeScript/JavaScript source content.
     * @return A CompiledFridaScript handle for the resulting binary.
     * @throws IOException If the compilation toolchain fails.
     */
    CompiledFridaScript compileTypeScript(String tsContent) throws IOException {
        final UUID uuid = UUID.randomUUID();
        final File tsFile = new File(mNodeInstallDir, FILE_PREFIX + uuid + TS_EXTENSION);
        final File jsFile = new File(mNodeInstallDir, JS_FILE_PREFIX + uuid + JS_EXTENSION);

        // Write the source file with the required Frida bridge import
        try (FileWriter writer = new FileWriter(tsFile)) {
            writer.write(FRIDA_JAVA_BRIDGE_IMPORT + tsContent);
        }

        // Execute the frida-compile command
        executeCommand(
                this.mRunUtil,
                NODE_SETUP_TIMEOUT_MS,
                ENV_COMMAND,
                FRIDA_COMPILE_BIN,
                COMPILE_FLAG_SOURCE_MAPS,
                COMPILE_FLAG_COMPRESS,
                tsFile.getCanonicalPath(),
                COMPILE_FLAG_OUTPUT,
                jsFile.getCanonicalPath());
        return new CompiledFridaScript(tsFile, jsFile);
    }

    private static NodePaths determineSource(Path installPath, Optional<URL> customUrl)
            throws IOException, URISyntaxException, BuildRetrievalError, JSONException {
        if (customUrl.isPresent()) {
            return new CustomUrlNodeSource(installPath, customUrl.get());
        }
        try {
            return new ManualNodeSource(installPath);
        } catch (FileNotFoundException e) {
            CLog.d("Manual setup not found: %s", e.getMessage());
        }
        try {
            return new ExistingNodeSource(installPath);
        } catch (FileNotFoundException e) {
            CLog.d("Existing node installation not found: %s", e.getMessage());
        }
        return new LatestLtsNodeSource(installPath);
    }

    private static IRunUtil setupRunUtil(File nodeBinaryDir, String version) throws IOException {
        IRunUtil runUtil = new RunUtil();
        runUtil.setWorkingDir(nodeBinaryDir);

        File nodeBin = new File(nodeBinaryDir, "node-" + version + "-linux-x64/bin");
        if (!nodeBin.exists() || !nodeBin.isDirectory()) {
            throw new FileNotFoundException(
                    "Node.js bin directory not found: " + nodeBin.getAbsolutePath());
        }

        // Fetch the system PATH and append the Node binary directory
        final String currentPath = System.getenv(ENV_PATH_KEY);
        final String updatedPath = nodeBin.getCanonicalPath() + ":" + currentPath;
        runUtil.setEnvVariable(ENV_PATH_KEY, updatedPath);
        final File packageJson = new File(nodeBinaryDir, PACKAGE_JSON_FILENAME);
        if (!packageJson.exists()) {
            final String npmExecutable = new File(nodeBin, NPM_BINARY_NAME).getCanonicalPath();
            executeCommand(
                    runUtil,
                    NODE_SETUP_TIMEOUT_MS,
                    npmExecutable,
                    NPM_INIT_COMMAND,
                    NPM_FORCE_YES_FLAG);
        }
        return runUtil;
    }

    private void verifyNodeInstallation(File nodeBinaryDir, String version) {
        File nodeBinDir = new File(nodeBinaryDir, "node-" + version + "-linux-x64/bin");
        boolean binariesExist =
                new File(nodeBinDir, NODE_BINARY_NAME).exists()
                        && new File(nodeBinDir, NPM_BINARY_NAME).exists();
        if (!binariesExist) {
            throw new RuntimeException("Node.js setup in " + nodeBinaryDir + " is incomplete.");
        }
    }

    private static void downloadAndExtractWithCache(URI uri, File destDir, File cacheDir)
            throws BuildRetrievalError, IOException {
        final FileDownloadCache cache = FileDownloadCacheFactory.getInstance().getCache(cacheDir);
        final File nodeTar = new File(destDir, TEMP_TAR_FILENAME);
        try {
            cache.fetchRemoteFile(new ArchiveDownloader(), uri.toString(), nodeTar);
            List<File> extractedFiles = TarUtil.unTar(nodeTar, destDir);

            // TODO: b/498794443 - Workaround: restore executable permissions for files in the 'bin'
            // directory.
            for (File file : extractedFiles) {
                if (file.isFile() && file.getParent() != null &&
                        file.getParent().endsWith(BIN_DIR_NAME)) {
                    file.setExecutable(true, false);
                }
            }

        } finally {
            if (nodeTar.exists()) {
                nodeTar.delete();
            }
        }
    }

    private static String getInstalledNodeVersion(File nodeInstallDir)
            throws FileNotFoundException, IOException {
        final IRunUtil runUtil = new RunUtil();
        runUtil.setWorkingDir(nodeInstallDir);
        final File[] extractedDirs = nodeInstallDir.listFiles(File::isDirectory);
        if (extractedDirs == null) {
            throw new FileNotFoundException("Node directory not found in " + nodeInstallDir);
        }
        File extractedRoot =
                Arrays.stream(extractedDirs)
                        .filter(dir -> dir.getName().startsWith("node-"))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new FileNotFoundException(
                                                "No extracted Node directory found in "
                                                        + nodeInstallDir));
        final File nodeExecutable = new File(extractedRoot, NODE_EXECUTABLE_RELATIVE_PATH);
        if (nodeExecutable == null) {
            throw new FileNotFoundException("Node executable not found in " + nodeInstallDir);
        }
        final String pathToNodeExecutable = nodeExecutable.getCanonicalPath();
        final String output =
                executeCommand(runUtil, NODE_SETUP_TIMEOUT_MS, pathToNodeExecutable, VERSION_FLAG)
                        .trim();
        final String version = (output != null) ? output.trim() : "";
        if (!NODE_VERSION_PATTERN.matcher(version).matches()) {
            throw new RuntimeException(
                    "Unable to determine Node.js version. Output: '" + version + "'");
        }
        return version;
    }

    /**
     * Checks if a specific Node.js version is already installed in the target path. This avoids
     * network calls by relying on the version string already known to the caller.
     */
    private static File findExistingInstallation(Path installDir) throws IOException {
        final String targetVersion = fetchLatestLTSNodeVersion();
        final File versionDir =
                new File(Paths.get(SYSTEM_TEMP_DIR, installDir.toString()).toFile(), targetVersion);
        if (!versionDir.exists()) {
            return null;
        }
        return versionDir;
    }

    /** Returns the version string if the JSONObject represents an LTS release, otherwise null. */
    private static String extractVersionIfLts(JSONObject version) {
        final Object lts = version.opt(JSON_KEY_LTS);
        if (lts instanceof String && !((String) lts).isEmpty()) {
            return version.optString(JSON_KEY_VERSION, null);
        }
        return null;
    }

    /**
     * Retrieves the latest Node.js LTS version string. Results are cached to minimize network
     * overhead and latency.
     */
    private static synchronized String fetchLatestLTSNodeVersion() throws IOException {
        if (mCachedLtsVersion != null) {
            return mCachedLtsVersion;
        }
        final URL url = new URL(NODEJS_DOWNLOAD_URL + "index.json");
        try (InputStream inputStream = url.openStream()) {
            // Read bytes in 'jsonText'.
            final String jsonText = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            final JSONArray versions = new JSONArray(new JSONTokener(jsonText));
            // Search for latest version.
            for (int idx = 0; idx < versions.length(); idx++) {
                mCachedLtsVersion = extractVersionIfLts(versions.getJSONObject(idx));
                if (mCachedLtsVersion != null) {
                    return mCachedLtsVersion;
                }
            }
            throw new IOException("No LTS version found in Node.js index");
        } catch (IOException | JSONException e) {
            throw new IOException("Error fetching or parsing Node.js LTS version", e);
        }
    }

    private static URI getNodeBinaryUri(String version) throws URISyntaxException {
        return new URI(NODEJS_DOWNLOAD_URL + version + "/node-" + version + "-linux-x64.tar.xz");
    }

    private static int meetsNodeVersionThreshold(String currentNodeVersion) {
        return SemanticVersion.parse(currentNodeVersion)
                .compareTo(SemanticVersion.parse(MIN_NODE_VERSION_SUPPORTED));
    }

    /**
     * Symbolic representation of a semantic version to eliminate array-index mapping and satisfy
     * the Google Baseline for Zero Magic Literals.
     */
    private static class SemanticVersion implements Comparable<SemanticVersion> {
        private final int major;
        private final int minor;
        private final int patch;

        SemanticVersion(int major, int minor, int patch) {
            this.major = major;
            this.minor = minor;
            this.patch = patch;
        }

        int major() {
            return major;
        }

        @Override
        public int compareTo(SemanticVersion other) {
            if (this.major != other.major) {
                return Integer.compare(this.major, other.major);
            }
            if (this.minor != other.minor) {
                return Integer.compare(this.minor, other.minor);
            }
            return Integer.compare(this.patch, other.patch);
        }

        static SemanticVersion parse(String version) {
            final String cleanVersion =
                    version.startsWith(VERSION_PREFIX)
                            ? version.substring(VERSION_PREFIX.length())
                            : version;
            final String[] parts = cleanVersion.split(VERSION_DELIMITER_REGEX);

            final int major =
                    (parts.length > MAJOR_VERSION_INDEX)
                            ? Integer.parseInt(parts[MAJOR_VERSION_INDEX])
                            : DEFAULT_VERSION_COMPONENT;
            final int minor =
                    (parts.length > MINOR_VERSION_INDEX)
                            ? Integer.parseInt(parts[MINOR_VERSION_INDEX])
                            : DEFAULT_VERSION_COMPONENT;
            final int patch =
                    (parts.length > PATCH_VERSION_INDEX)
                            ? Integer.parseInt(parts[PATCH_VERSION_INDEX])
                            : DEFAULT_VERSION_COMPONENT;

            return new SemanticVersion(major, minor, patch);
        }
    }

    static String executeCommand(IRunUtil runUtil, long timeoutMs, String... command) {
        final CommandResult result = runUtil.runTimedCmd(timeoutMs, command);
        if (result.getStatus() != CommandStatus.SUCCESS || result.getExitCode() != 0) {
            throw new RuntimeException("Command failed: " + result.toString());
        }
        return result.getStdout();
    }

    private static void showManualSetupInstructionsForNode(
            Path installPath, String version, Exception e)
            throws FileNotFoundException,
                    URISyntaxException,
                    IllegalArgumentException,
                    FileSystemNotFoundException,
                    SecurityException,
                    IOException,
                    UnsupportedOperationException {
        final File manualInstallationDir =
                Paths.get(SYSTEM_TEMP_DIR, installPath.toString(), MANUAL_SETUP_DIR_NAME).toFile();
        final String expectedExtractPath = manualInstallationDir.getCanonicalPath();
        final String latestLtsNodeVersion = version != null ? version : VERSION_PLACEHOLDER;
        final String versionedNodeDirName = "node-" + latestLtsNodeVersion + "-linux-x64";
        final String nodeJsArchiveExample =
                NODEJS_DOWNLOAD_URL
                        + latestLtsNodeVersion
                        + "/node-"
                        + latestLtsNodeVersion
                        + "-linux-x64.tar.xz";
        throw new RuntimeException(
                MANUAL_SETUP_INSTRUCTIONS
                        .replace("{DOWNLOAD_URL}", NODEJS_DOWNLOAD_URL)
                        .replace("{ARCHIVE_URL}", nodeJsArchiveExample)
                        .replace("{EXTRACT_PATH}", expectedExtractPath)
                        .replace("{VERSION}", latestLtsNodeVersion)
                        .replace("{DIR_NAME}", versionedNodeDirName),
                e);
    }

    String getMajorLTSNodeVersion() throws IOException {
        return String.valueOf(SemanticVersion.parse(fetchLatestLTSNodeVersion()).major());
    }
}
