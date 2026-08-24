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

package com.android.perflib.ivi.cujs.multiuser;

import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.UserInfo;
import com.android.tradefed.log.LogUtil.CLog;

import java.util.Map;

/**
 * Performance test for measuring user switch latency to an existing secondary user.
 *
 * <p>This test switches to an existing non-guest secondary user on the device, or creates a
 * temporary secondary user if none exists.
 */
public class SwitchToExistingSecondaryUserTest extends BaseHsumUserSwitchTest {

    private static final String DEFAULT_TEST_USER_NAME = "PerfLibTestUser";

    @Override
    protected int prepareTargetUser(int toUserId, Map<Integer, UserInfo> userInfos)
            throws DeviceNotAvailableException, ConfigurationException {
        int targetUserId = toUserId;
        if (targetUserId == -1) {
            targetUserId = findOrCreateSecondaryUser(userInfos);
        } else {
            validateNonSystemFullUser(targetUserId, userInfos);
        }

        skipSetupWizard(targetUserId);
        switchUser(targetUserId);

        return targetUserId;
    }

    @Override
    public void setUpIteration() throws DeviceNotAvailableException {
        if (getDevice().getCurrentUser() != mFromUserId) {
            switchUser(mFromUserId);
        }
        getDevice().stopUser(mToUserId, /* waitFlag= */ true, /* forceFlag= */ true);
    }

    @Override
    public void triggerCuj() throws DeviceNotAvailableException {
        switchUser(mToUserId);
    }

    private int findOrCreateSecondaryUser(Map<Integer, UserInfo> userInfos)
            throws DeviceNotAvailableException {
        int targetUserId = -1;

        for (UserInfo userInfo : userInfos.values()) {
            if (userInfo.isSecondary() && !userInfo.isGuest() && userInfo.userId() != mFromUserId) {
                CLog.i("Selected existing secondary user %d as to-user.", userInfo.userId());
                targetUserId = userInfo.userId();
                break;
            }
        }

        if (targetUserId == -1) {
            CLog.i("Target secondary user not found, creating new secondary user.");
            targetUserId = getDevice().createUser(DEFAULT_TEST_USER_NAME);
            if (targetUserId <= 0) {
                throw new IllegalStateException(
                        "Failed to create new secondary user. Received invalid user ID: "
                                + targetUserId);
            }
            mCreatedUserId = targetUserId;
        }

        return targetUserId;
    }
}
