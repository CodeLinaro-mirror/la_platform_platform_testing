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

import com.android.tradefed.build.BuildRetrievalError;
import com.android.tradefed.build.IFileDownloader;
import com.android.tradefed.util.FileUtil;

import org.tukaani.xz.XZInputStream;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLConnection;

/** A custom file downloader that supports downloading and extracting .xz-compressed files. */
public class ArchiveDownloader implements IFileDownloader {

    /** {@inheritDoc} */
    @Override
    public File downloadFile(String remoteFilePath) throws BuildRetrievalError {
        throw new UnsupportedOperationException();
    }

    /** {@inheritDoc} */
    @Override
    public void downloadFile(String relativeRemotePath, File destFile) throws BuildRetrievalError {
        try {
            downloadAndExtractXz(relativeRemotePath, destFile);
        } catch (IOException e) {
            // Forward the specific exception with context rather than failing silently
            throw new BuildRetrievalError("Failed to download or extract the archive.", e);
        }
    }

    /**
     * Downloads and extracts an XZ-compressed file from a URL. This private helper encapsulates the
     * specific format mechanics.
     *
     * @param url The remote path to the file.
     * @param dest The local destination file.
     * @throws IOException If a network or extraction error occurs.
     */
    private void downloadAndExtractXz(String url, File dest) throws IOException {
        final URLConnection conn = URI.create(url).toURL().openConnection();
        try (XZInputStream in = new XZInputStream(conn.getInputStream())) {
            FileUtil.writeToFile(in, dest);
        }
    }
}
