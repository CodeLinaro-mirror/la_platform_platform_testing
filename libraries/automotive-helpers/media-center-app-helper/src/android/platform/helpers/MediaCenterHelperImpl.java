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
import android.app.UiAutomation;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.platform.helpers.ScrollUtility.ScrollActions;
import android.platform.helpers.ScrollUtility.ScrollDirection;
import android.platform.helpers.exceptions.UnknownUiException;
import android.platform.spectatio.utils.SpectatioUiUtil;
import android.util.Log;

import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.Direction;
import androidx.test.uiautomator.UiObject;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.UiObjectNotFoundException;

import java.util.List;
import java.util.regex.Pattern;

/** Helper class for functional test for Mediacenter test */
public class MediaCenterHelperImpl extends AbstractStandardAppHelper implements IAutoMediaHelper {

    private static final String LOG_TAG = MediaCenterHelperImpl.class.getSimpleName();

    private static final int WAIT_MS = 15000;
    private static final String RADIO_APP = "Radio";
    private static final String NEWS_APP = "News";
    private MediaSessionManager mMediaSessionManager;
    private UiAutomation mUiAutomation;

    private HelperAccessor<IAutoAppGridHelper> mAppGridHelper =
            new HelperAccessor<>(IAutoAppGridHelper.class);

    private ScrollUtility mScrollUtility;
    private ScrollActions mScrollAction;
    private BySelector mBackwardButtonSelector;
    private BySelector mForwardButtonSelector;
    private BySelector mScrollableElementSelector;
    private ScrollDirection mScrollDirection;

    public MediaCenterHelperImpl(Instrumentation instr) {
        super(instr);
        mUiAutomation = instr.getUiAutomation();
        mUiAutomation.adoptShellPermissionIdentity("android.permission.MEDIA_CONTENT_CONTROL");
        mMediaSessionManager =
                (MediaSessionManager)
                        instr.getContext().getSystemService(Context.MEDIA_SESSION_SERVICE);
        mScrollUtility = ScrollUtility.getInstance(getSpectatioUiUtil());
        mScrollAction =
                ScrollActions.valueOf(
                        getActionFromConfig(AutomotiveConfigConstants.MEDIA_APP_SCROLL_ACTION));
        mBackwardButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_SCROLL_FORWARD_BUTTON);
        mForwardButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_SCROLL_BACKWARD_BUTTON);
        mScrollableElementSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_SCROLL_ELEMENT);
        mScrollDirection =
                ScrollDirection.valueOf(
                        getActionFromConfig(AutomotiveConfigConstants.MEDIA_APP_SCROLL_DIRECTION));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void exit() {
        Log.i(LOG_TAG, "Going to the Homescreen");
        getSpectatioUiUtil().pressHome();
        getSpectatioUiUtil().waitNSeconds(5);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getLauncherName() {
        throw new UnsupportedOperationException("Operation not supported.");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void dismissInitialDialogs() {
        // Nothing to dismiss
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean scrollUpOnePage() {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean scrollDownOnePage() {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getPackage() {
        return getPackageFromConfig(AutomotiveConfigConstants.MEDIA_CENTER_PACKAGE);
    }

    /**
     * {@inheritDoc}
     */
    public void open() {
        openMediaApp();
    }

    private void openMediaApp() {
        Log.i(LOG_TAG, "Opening the media application");
        getSpectatioUiUtil().pressHome();
        getSpectatioUiUtil().waitForIdle();
        getSpectatioUiUtil()
                .executeShellCommand(
                        getCommandFromConfig(
                                AutomotiveConfigConstants.MEDIA_LAUNCH_BLUETOOTH_AUDIO_COMMAND));
    }

    /**
     * {@inheritDoc}
     */
    public void playMedia() {
        Log.i(LOG_TAG, "Playing the media song");
        if (isPlaying()) {
            return;
        }
        BySelector playButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.PLAY_PAUSE_BUTTON);
        UiObject2 playButton = getSpectatioUiUtil().findUiObject(playButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(playButton, AutomotiveConfigConstants.PLAY_PAUSE_BUTTON);
        getSpectatioUiUtil().clickAndWait(playButton);
        getSpectatioUiUtil().waitForIdle();
    }

    /**
     * {@inheritDoc}
     */
    public void playPauseMediaFromHomeScreen() {
        BySelector playButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_PAUSE_BUTTON);
        UiObject2 playButtonHomeScreen = getSpectatioUiUtil().waitForUiObject(playButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        playButtonHomeScreen, AutomotiveConfigConstants.MEDIA_CARD_PAUSE_BUTTON);
        getSpectatioUiUtil().clickAndWait(playButtonHomeScreen);
        getSpectatioUiUtil().waitForIdle();
    }

    /**
     * {@inheritDoc}
     */
    public void pauseMedia() {
        Log.i(LOG_TAG, "Pausing the song");
        if (!isPlaying()) {
            playMedia();
        }
        BySelector pauseButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.PLAY_PAUSE_BUTTON);
        UiObject2 pauseButton = getSpectatioUiUtil().findUiObject(pauseButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(pauseButton, AutomotiveConfigConstants.PLAY_PAUSE_BUTTON);
        getSpectatioUiUtil().clickAndWait(pauseButton);
        getSpectatioUiUtil().waitForIdle();
        Log.i(LOG_TAG, "Song should be paused");
    }

    /** {@inheritDoc} */
    public void clickNextTrack() {
        Log.i(LOG_TAG, "Click the next track");
        BySelector nextTrackButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.NEXT_BUTTON);
        UiObject2 nextTrackButton = getSpectatioUiUtil().findUiObject(nextTrackButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(nextTrackButton, AutomotiveConfigConstants.NEXT_BUTTON);
        getSpectatioUiUtil().clickAndWait(nextTrackButton);
        getSpectatioUiUtil().waitForIdle();
    }

    /**
     * {@inheritDoc}
     */
    public void clickNextTrackFromHomeScreen() {
        BySelector nextTrackButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_NEXT_BUTTON);
        UiObject2 nextTrackHomeScreenButton =
                getSpectatioUiUtil().findUiObject(nextTrackButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        nextTrackHomeScreenButton,
                        AutomotiveConfigConstants.MEDIA_CARD_NEXT_BUTTON);
        getSpectatioUiUtil().clickAndWait(nextTrackHomeScreenButton);
        getSpectatioUiUtil().waitForIdle();
    }

    /**
     * {@inheritDoc}
     */
    public void clickPreviousTrack() {
        Log.i(LOG_TAG, "Click the previous track");
        BySelector previousTrackButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.PREVIOUS_BUTTON);
        UiObject2 previousTrackMediaCenterButton =
                getSpectatioUiUtil().findUiObject(previousTrackButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        previousTrackMediaCenterButton, AutomotiveConfigConstants.PREVIOUS_BUTTON);
        getSpectatioUiUtil().clickAndWait(previousTrackMediaCenterButton);
        getSpectatioUiUtil().waitForIdle();
    }

    /**
     * {@inheritDoc}
     */
    public void clickPreviousTrackFromHomeScreen() {
        BySelector previousTrackButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_PREVIOUS_BUTTON);
        UiObject2 previousTrackHomeScreenButton =
                getSpectatioUiUtil().waitForUiObject(previousTrackButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        previousTrackHomeScreenButton,
                        AutomotiveConfigConstants.MEDIA_CARD_PREVIOUS_BUTTON);
        getSpectatioUiUtil().clickAndWait(previousTrackHomeScreenButton);
        getSpectatioUiUtil().wait5Seconds();
    }

    /**
     * {@inheritDoc}
     */
    public void clickShuffleAll() {
        BySelector shufflePlaylistButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.SHUFFLE_BUTTON);
        UiObject2 shufflePlaylistButton =
                getSpectatioUiUtil().findUiObject(shufflePlaylistButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(shufflePlaylistButton, AutomotiveConfigConstants.SHUFFLE_BUTTON);
        getSpectatioUiUtil().clickAndWait(shufflePlaylistButton);
        getSpectatioUiUtil().wait5Seconds();
    }

    /**
     * TODO - Keeping the empty functions for now, to avoid the compilation error in Vendor it will
     * be removed after vendor clean up (b/266449779)
     */

    /**
     * Click the nth instance among the visible menu items
     */
    public void clickMenuItem(int instance) {
    }

    /**
     * TODO - Keeping the empty functions for now, to avoid the compilation error in Vendor it will
     * be removed after vendor clean up (b/266449779)
     */

    /**
     * {@inheritDoc}
     */
    @Override
    public void openMenuWith(String... menuOptions) {
    }

    /**
     * TODO - Keeping the empty functions for now, to avoid the compilation error in Vendor it will
     * be removed after vendor clean up (b/266449779)
     */

    /**
     * {@inheritDoc}
     */
    @Override
    public void openNowPlayingWith(String trackName) {
    }

    /**
     * {@inheritDoc}
     */
    public String getMediaTrackName() {
        String track;
        BySelector mediaControlSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MINIMIZED_MEDIA_CONTROLS);
        UiObject2 mediaControl = getSpectatioUiUtil().findUiObject(mediaControlSelector);

        if (mediaControl != null) {
            track = getMediaTrackNameFromMinimizedControl();
        } else {
            track = getMediaTrackNameFromPlayback();
        }
        return track;
    }

    /**
     * {@inheritDoc}
     */
    public String getMediaTrackNameFromHomeScreen() {
        String trackName;
        BySelector trackNameSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.TRACK_NAME_HOME_SCREEN);
        UiObject2 trackNamexTextHomeScreen = getSpectatioUiUtil().findUiObject(trackNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        trackNamexTextHomeScreen, AutomotiveConfigConstants.TRACK_NAME_HOME_SCREEN);
        trackName = getSpectatioUiUtil().getTextForUiElement(trackNamexTextHomeScreen);
        return trackName;
    }

    private String getMediaTrackNameFromMinimizedControl() {
        String trackName;
        BySelector trackNameSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.TRACK_NAME_MINIMIZED_CONTROL);
        UiObject2 trackNameTextMinimizeControl =
                getSpectatioUiUtil().findUiObject(trackNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        trackNameTextMinimizeControl,
                        AutomotiveConfigConstants.TRACK_NAME_MINIMIZED_CONTROL);
        trackName = trackNameTextMinimizeControl.getText();
        return trackName;
    }

    private String getMediaTrackNameFromPlayback() {
        String trackName;
        BySelector trackNameSelector = getUiElementFromConfig(AutomotiveConfigConstants.TRACK_NAME);
        UiObject2 trackNameTextPlayback = getSpectatioUiUtil().findUiObject(trackNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(trackNameTextPlayback, AutomotiveConfigConstants.TRACK_NAME);
        trackName = trackNameTextPlayback.getText();
        return trackName;
    }

    /**
     * {@inheritDoc}
     */
    public void goBackToMediaHomePage() {
        minimizeNowPlaying();
        BySelector back_btnSelector = getUiElementFromConfig(AutomotiveConfigConstants.BACK_BUTTON);
        UiObject2 back_btn = getSpectatioUiUtil().findUiObject(back_btnSelector);
        getSpectatioUiUtil().validateUiObject(back_btn, AutomotiveConfigConstants.BACK_BUTTON);
        while (back_btn != null) {
            getSpectatioUiUtil().clickAndWait(back_btn);
            getSpectatioUiUtil().wait5Seconds();
            back_btn = getSpectatioUiUtil().findUiObject(back_btnSelector);
        }
    }

    /** Minimize the Now Playing window. */
    /**
     * {@inheritDoc}
     */
    @Override
    public void minimizeNowPlaying() {
        Log.i(LOG_TAG, "Minizing the Now Playing");
        getSpectatioUiUtil().wait5Seconds();
        BySelector trackNameSelector = getUiElementFromConfig(AutomotiveConfigConstants.TRACK_NAME);
        UiObject2 trackNameText = getSpectatioUiUtil().findUiObject(trackNameSelector);
        if (trackNameText != null) {
            trackNameText.swipe(Direction.DOWN, 1.0f, 500);
        }
    }

    /** Maximize the Now Playing window. */
    /**
     * {@inheritDoc}
     */
    @Override
    public void maximizeNowPlaying() {
        Log.i(LOG_TAG, "Maximizing the Now Playing");
        BySelector trackNameSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MINIMIZED_MEDIA_CONTROLS);
        UiObject2 trackNameText = getSpectatioUiUtil().findUiObject(trackNameSelector);
        if (trackNameText != null) {
            trackNameText.click();
        }
    }

    /**
     * Scrolls through the list in search of the provided menu
     *
     * @param menu : menu to search
     * @return UiObject found for the menu searched
     */
    private UiObject selectByName(String menu) throws UiObjectNotFoundException {
        UiObject menuListItem = null;

        /**
         * TODO - Keeping the empty functions for now, to avoid the compilation error in Vendor it
         * will be removed after vendor clean up (b/266449779)
         */
        return menuListItem;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isPlaying() {
        Log.i(LOG_TAG, "Checking if the song is playing");
        List<MediaController> controllers = mMediaSessionManager.getActiveSessions(null);
        if (controllers.size() == 0) {
            throw new RuntimeException("Unable to find Media Controller");
        }
        PlaybackState state = controllers.get(0).getPlaybackState();
        return state.getState() == PlaybackState.STATE_PLAYING;
    }

    @Override
    public boolean isPaused() {
        Log.i(LOG_TAG, "Checking if the song is paused");
        List<MediaController> controllers = mMediaSessionManager.getActiveSessions(null);
        if (controllers.size() == 0) {
            throw new RuntimeException("Unable to find Media Controller");
        }
        PlaybackState state = controllers.get(0).getPlaybackState();
        return state.getState() == PlaybackState.STATE_PAUSED;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getMediaAppTitle() {
        BySelector mediaAppTitleSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_TITLE);
        UiObject2 mediaAppTitle = getSpectatioUiUtil().findUiObject(mediaAppTitleSelector);
        getSpectatioUiUtil()
                .validateUiObject(mediaAppTitle, AutomotiveConfigConstants.MEDIA_APP_TITLE);
        return mediaAppTitle.getText();
    }

    @Override
    public boolean isRadioAppLaunched() {
        BySelector radioAppSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.RADIO_APP_TITLE);
        return getSpectatioUiUtil().hasUiElement(radioAppSelector);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void openMediaAppMenuItems() {
        BySelector mediaDropDownMenuSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_DROP_DOWN_MENU);
        List<UiObject2> menuItemElements =
                getSpectatioUiUtil().findUiObjects(mediaDropDownMenuSelector);
        getSpectatioUiUtil()
                .validateUiObjects(
                        menuItemElements, AutomotiveConfigConstants.MEDIA_APP_DROP_DOWN_MENU);
        if (menuItemElements.size() == 0) {
            throw new UnknownUiException("Unable to find Media drop down.");
        }
        // Media menu drop down is the last item in Media App Screen
        int positionOfMenuItemDropDown = menuItemElements.size() - 1;
        getSpectatioUiUtil().clickAndWait(menuItemElements.get(positionOfMenuItemDropDown));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean areMediaAppsPresent(List<String> mediaAppsNames) {
        BySelector mediaAppPageTitleSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APPS_GRID_TITLE);
        UiObject2 mediaAppPageTitle = getSpectatioUiUtil().findUiObject(mediaAppPageTitleSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        mediaAppPageTitle, AutomotiveConfigConstants.MEDIA_APPS_GRID_TITLE);
        if (mediaAppsNames == null || mediaAppsNames.size() == 0) {
            return false;
        }
        // Scroll and find media apps in Media App Grid
        for (String expectedApp : mediaAppsNames) {
            UiObject2 mediaApp =
                    scrollAndFindApp(
                            By.text(Pattern.compile(expectedApp, Pattern.CASE_INSENSITIVE)));
            if (mediaApp == null || !mediaApp.getText().equals(expectedApp)) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void openApp(String appName) {
        getSpectatioUiUtil().wait1Second(); // to avoid stale object error
        UiObject2 app = scrollAndFindApp(By.text(appName));
        if (app != null) {
            getSpectatioUiUtil().clickAndWait(app);
        } else {
            throw new IllegalStateException(String.format("App %s cannot be found", appName));
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void openMediaAppSettingsPage() {
        BySelector menuItemElementSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_DROP_DOWN_MENU);
        List<UiObject2> menuItemElements =
                getSpectatioUiUtil().findUiObjects(menuItemElementSelector);
        getSpectatioUiUtil()
                .validateUiObjects(
                        menuItemElements, AutomotiveConfigConstants.MEDIA_APP_DROP_DOWN_MENU);
        int settingsItemPosition = menuItemElements.size() - 2;
        getSpectatioUiUtil().clickAndWait(menuItemElements.get(settingsItemPosition));
    }

    /** {@inheritDoc} */
    @Override
    public void openTestMediaAppSettings() {
        BySelector testMediaAppSettingsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_SETTINGS);
        UiObject2 testMediaAppSettings =
                getSpectatioUiUtil().findUiObject(testMediaAppSettingsSelector);
        getSpectatioUiUtil().clickAndWait(testMediaAppSettings);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isTestMediaAppSettingsDisplayed() {
        BySelector testMediaAppSettingsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_SETTINGS);
        getSpectatioUiUtil().waitForUiObject(testMediaAppSettingsSelector);

        return getSpectatioUiUtil().hasUiElement(testMediaAppSettingsSelector);
    }

    /** {@inheritDoc} */
    @Override
    public void openTestMediaApp() {
        mAppGridHelper.get().open();
        mAppGridHelper.get().openApp("Test Media App");
    }

    /** {@inheritDoc} */
    @Override
    public void openUsingAppGrid() {
        // TODO(b/503201901): Use UI interaction via AppGrid for physical devices.
        // Note: This logic is incompatible with Cuttlefish (CF) environments.
        mAppGridHelper.get().open();
        getSpectatioUiUtil().waitForIdle();
        String searchName = getActionFromConfig(AutomotiveConfigConstants.TEST_MEDIA_APP_NAME);
        BySelector selector =
                getUiElementFromConfig(AutomotiveConfigConstants.TEST_MEDIA_APP_SELECTOR);
        try {
            mAppGridHelper.get().openApp(searchName);
        } catch (RuntimeException e) {
            Log.w(
                    LOG_TAG,
                    String.format(
                            "Failed to open app with name '%s', trying selector.", searchName));
            UiObject2 appIcon = getSpectatioUiUtil().findUiObject(selector);
            if (appIcon != null) {
                appIcon.click();
            } else {
                throw new RuntimeException(
                        String.format(
                                "Could not find Media App using name '%s' or selector '%s'.",
                                searchName, selector),
                        e);
            }
        }
    }

    /** {@inheritDoc} */
    @Override
    public void openTestMediaAppCommand() {
        Log.i(LOG_TAG, "Opening the test media application");
        getSpectatioUiUtil().pressHome();
        getSpectatioUiUtil().waitForIdle();
        getSpectatioUiUtil()
                .executeShellCommand(
                        getCommandFromConfig(
                                AutomotiveConfigConstants.TEST_MEDIA_APP_LAUNCH_COMMAND));
    }

    /** {@inheritDoc} */
    @Override
    public void waitUntilTheElementPresent(String elementText) {
        BySelector elementSelector = By.text(elementText);
        getSpectatioUiUtil().waitForUiObject(elementSelector);
    }

    /** {@inheritDoc} */
    @Override
    public void openTestMediaAppSearch() {
        BySelector testMediaAppSearchSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_SEARCH);
        UiObject2 testMediaAppSearch =
                getSpectatioUiUtil().findUiObject(testMediaAppSearchSelector);
        getSpectatioUiUtil().clickAndWait(testMediaAppSearch);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isMediaSearchRestrictedMessagedDisplayed() {
        BySelector testMediaAppSearchRestrictedMessageSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_SEARCH_RESTRICTED_MESSAGE);
        UiObject2 testMediaAppSearchRestrictedMessage =
                getSpectatioUiUtil().findUiObject(testMediaAppSearchRestrictedMessageSelector);
        return testMediaAppSearchRestrictedMessage != null;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isSearchBarTakingInput() {
        BySelector searchBarSelector = getUiElementFromConfig(AutomotiveConfigConstants.SEARCH_BOX);
        UiObject2 searchBar = getSpectatioUiUtil().findUiObject(searchBarSelector);
        String initialText = searchBar.getText();
        searchBar.setText("input");
        String inputText = searchBar.getText();
        return (!initialText.equals(inputText));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getMediaAppUserNotLoggedInErrorMessage() {
        BySelector noLoginMsgSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_NO_LOGIN_MSG);
        UiObject2 noLoginMsg = getSpectatioUiUtil().findUiObject(noLoginMsgSelector);
        getSpectatioUiUtil()
                .validateUiObject(noLoginMsg, AutomotiveConfigConstants.MEDIA_APP_NO_LOGIN_MSG);
        return noLoginMsg.getText();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void selectMediaTrack(String... menuOptions) {
        for (String option : menuOptions) {
            UiObject2 mediaTrack =
                    scrollAndFindApp(By.text(Pattern.compile(option, Pattern.CASE_INSENSITIVE)));
            getSpectatioUiUtil()
                    .validateUiObject(mediaTrack, String.format("media track: %s", option));
            mediaTrack.click();
            getSpectatioUiUtil().waitForIdle();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isBluetoothAudioDisconnectedLabelVisible() {
        BySelector isBluetoothAudioDisconnectedLabel =
                getUiElementFromConfig(AutomotiveConfigConstants.BLUETOOTH_DISCONNECTED_LABEL);
        getSpectatioUiUtil().waitForUiObject(isBluetoothAudioDisconnectedLabel, WAIT_MS);
        return getSpectatioUiUtil().hasUiElement(isBluetoothAudioDisconnectedLabel);
    }

    /** {@inheritDoc} */
    @Override
    public void clickOnSongFromMediaCardPlaylist(int index) {
        BySelector songInPlaylist =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_SONG);
        List<UiObject2> songInPlaylistObject = getSpectatioUiUtil().findUiObjects(songInPlaylist);
        getSpectatioUiUtil()
                .validateUiObjects(songInPlaylistObject, AutomotiveConfigConstants.MEDIA_CARD_SONG);
        getSpectatioUiUtil().clickAndWait(songInPlaylistObject.get(index));
    }

    /** {@inheritDoc} */
    @Override
    public void waitForBluetoothAudioDisconnectedLabelToDisappear() {
        BySelector isBluetoothAudioDisconnectedLabel =
                getUiElementFromConfig(AutomotiveConfigConstants.BLUETOOTH_DISCONNECTED_LABEL);
        getSpectatioUiUtil().waitForUiObjectToBeGone(isBluetoothAudioDisconnectedLabel, WAIT_MS);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isConnectToBluetoothLabelVisible() {
        BySelector connectToBluetoothLabel =
                getUiElementFromConfig(AutomotiveConfigConstants.CONNECT_TO_BLUETOOTH);
        getSpectatioUiUtil().waitForUiObject(connectToBluetoothLabel, WAIT_MS);
        return getSpectatioUiUtil().hasUiElement(connectToBluetoothLabel);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isCancelButtonVisible() {
        BySelector cancelBluetoothAudioConncetionButton =
                getUiElementFromConfig(AutomotiveConfigConstants.CANCEL_BT_AUDIO_CONNECTION_BUTTON);
        getSpectatioUiUtil().waitForUiObject(cancelBluetoothAudioConncetionButton, WAIT_MS);
        return getSpectatioUiUtil().hasUiElement(cancelBluetoothAudioConncetionButton);
    }

    private UiObject2 scrollAndFindApp(BySelector selector) {

        UiObject2 object =
                mScrollUtility.scrollAndFindUiObject(
                        mScrollAction,
                        mScrollDirection,
                        mForwardButtonSelector,
                        mBackwardButtonSelector,
                        mScrollableElementSelector,
                        selector,
                        String.format("Scroll through media app grid to find %s", selector));
        getSpectatioUiUtil()
                .validateUiObject(object, String.format("Given media app %s", selector));
        return object;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void openBluetoothMediaApp() {
        // TODO: Temporarily changed the logic to open BT Audio using Appgrid b/475056097
        //       b/418063595 refers launching BT Audio media service based on device type
        mAppGridHelper.get().open();
        mAppGridHelper.get().openApp("Bluetooth Audio");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void clickOnBluetoothToggle() {
        BySelector cenableDisableBluetoothToggle =
                getUiElementFromConfig(AutomotiveConfigConstants.ENABLE_DISABLE_BT_TOGGLE);
        UiObject2 cenableDisableBluetooth =
                getSpectatioUiUtil().findUiObject(cenableDisableBluetoothToggle);
        getSpectatioUiUtil()
                .validateUiObject(
                        cenableDisableBluetooth,
                        AutomotiveConfigConstants.ENABLE_DISABLE_BT_TOGGLE);
        getSpectatioUiUtil().clickAndWait(cenableDisableBluetooth);
        getSpectatioUiUtil().wait5Seconds();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void cancelBluetoothAudioConncetion() {
        BySelector cancelBluetoothAudioConncetionButton =
                getUiElementFromConfig(AutomotiveConfigConstants.CANCEL_BT_AUDIO_CONNECTION_BUTTON);
        UiObject2 cancelBluetoothAudioConncetion =
                getSpectatioUiUtil().findUiObject(cancelBluetoothAudioConncetionButton);
        getSpectatioUiUtil()
                .validateUiObject(
                        cancelBluetoothAudioConncetion,
                        AutomotiveConfigConstants.CANCEL_BT_AUDIO_CONNECTION_BUTTON);
        getSpectatioUiUtil().clickAndWait(cancelBluetoothAudioConncetion);
        getSpectatioUiUtil().wait5Seconds();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void scrollPlayListDown() {
        int scrollCount = 0;
        int MAX_SCROLL_COUNT = 10;
        boolean canScroll = true;
        while (canScroll && scrollCount < MAX_SCROLL_COUNT) {
            canScroll = getSpectatioUiUtil()
                    .scrollUsingButton(getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_SCROLL_DOWN_BUTTON));
            scrollCount++;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void clickOnSongFromPlaylist(int index) {
        BySelector songInPlaylist =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_SONG_IN_PLAYLIST);
        List<UiObject2> songInPlaylistObject = getSpectatioUiUtil().findUiObjects(songInPlaylist);
        getSpectatioUiUtil()
                .validateUiObjects(
                        songInPlaylistObject, AutomotiveConfigConstants.MEDIA_SONG_IN_PLAYLIST);
        getSpectatioUiUtil().clickAndWait(songInPlaylistObject.get(index));
        getSpectatioUiUtil().wait5Seconds();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getArtistrTitle() {
        BySelector artistTitle =
                getUiElementFromConfig(AutomotiveConfigConstants.ARTIST_TITLE);
        UiObject2 objectArtistTitle = getSpectatioUiUtil().findUiObject(artistTitle);
        getSpectatioUiUtil()
                .validateUiObject(objectArtistTitle, AutomotiveConfigConstants.ARTIST_TITLE);
        return objectArtistTitle.getText().trim();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getAlbumTitle() {
        BySelector albumTitle =
                getUiElementFromConfig(AutomotiveConfigConstants.ALBUM_TITLE);
        UiObject2 objectAlbumTitle = getSpectatioUiUtil().findUiObject(albumTitle);
        getSpectatioUiUtil()
                .validateUiObject(objectAlbumTitle, AutomotiveConfigConstants.ALBUM_TITLE);
        return objectAlbumTitle.getText().trim();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getSongCurrentPlayingTime() {
        BySelector songCurrentTime =
                getUiElementFromConfig(AutomotiveConfigConstants.CURRENT_SONG_TIME);
        UiObject2 objectSongCurrentTime = getSpectatioUiUtil().findUiObject(songCurrentTime);
        getSpectatioUiUtil()
                .validateUiObject(objectSongCurrentTime, AutomotiveConfigConstants.CURRENT_SONG_TIME);
        return objectSongCurrentTime.getText().trim();
    }

    /** {@inheritDoc} */
    @Override
    public boolean isAlbumThumbnailDisplaying() {
        BySelector albumThumbnailSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.ALBUM_THUMBNAIL);
        UiObject2 albumThumbnail = getSpectatioUiUtil().findUiObject(albumThumbnailSelector);
        return albumThumbnail != null;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getCurrentSongMaxPlayingTime() {
        BySelector songMaxPlayingTime =
                getUiElementFromConfig(AutomotiveConfigConstants.MAX_SONG_TIME);
        UiObject2 objectSongMaxPlayingTime = getSpectatioUiUtil().findUiObject(songMaxPlayingTime);
        getSpectatioUiUtil()
                .validateUiObject(objectSongMaxPlayingTime, AutomotiveConfigConstants.MAX_SONG_TIME);
        return objectSongMaxPlayingTime.getText().trim();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isNowPlayingLabelVisible() {
        BySelector isNowPlayingLabel =
                getUiElementFromConfig(AutomotiveConfigConstants.MOW_PLAYING_LABEL);
        return getSpectatioUiUtil().hasUiElement(isNowPlayingLabel);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isPlaylistIconVisible() {
        BySelector playlistIcon =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_PLAYLIST_ICON);
        return getSpectatioUiUtil().hasUiElement(playlistIcon);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void clickOnPlaylistIcon() {
        BySelector playlistIcon =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_PLAYLIST_ICON);
        UiObject2 playlistIconObject = getSpectatioUiUtil().findUiObject(playlistIcon);
        getSpectatioUiUtil()
                .validateUiObject(
                        playlistIconObject, AutomotiveConfigConstants.MEDIA_PLAYLIST_ICON);
        getSpectatioUiUtil().clickAndWait(playlistIconObject);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isPlaylistScrollUpVisible() {
        BySelector playlistScrollUp =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_QUEUE_SCROLL_UP);
        return getSpectatioUiUtil().hasUiElement(playlistScrollUp);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isPlaylistScrollDownVisible() {
        BySelector playlistScrollDown =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_APP_QUEUE_SCROLL_DOWN);
        return getSpectatioUiUtil().hasUiElement(playlistScrollDown);
    }

    /** {@inheritDoc} */
    @Override
    public void grantRestrictedPermissionsForBTMedia(String permission) {
        if (permission == null || permission.length() < 1) {
            throw new UnknownUiException("Permission must be provided");
        }
        mUiAutomation.adoptShellPermissionIdentity(permission);
    }

    /** {@inheritDoc} */
    @Override
    public void navigateMediaAppCategories(String automotiveconfig) {
        BySelector mediaAppCategSelector = getUiElementFromConfig(automotiveconfig);
        UiObject2 mediaAppCategField = getSpectatioUiUtil().findUiObject(mediaAppCategSelector);

        getSpectatioUiUtil()
                .validateUiObject(
                        mediaAppCategField, String.format("Media Category: %s", automotiveconfig));
        getSpectatioUiUtil().clickAndWait(mediaAppCategField);
        getSpectatioUiUtil().waitForIdle();
    }

    /** {@inheritDoc} */
    @Override
    public boolean checkPlayingTrackFromMediaAppCategories(String automotiveconfig, String track) {
        minimizeNowPlaying();
        navigateMediaAppCategories(automotiveconfig);
        selectMediaTrack(track);
        return getMediaTrackName().equals(track);
    }

    /** {@inheritDoc} */
    @Override
    public void clickMediaCardThumbnail() {
        BySelector mediaThumbnailIcon =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_TEST_APP_THUMBNAIL);
        UiObject2 mediaThumbnailIconObject = getSpectatioUiUtil().findUiObject(mediaThumbnailIcon);
        getSpectatioUiUtil()
                .validateUiObject(
                        mediaThumbnailIconObject,
                        AutomotiveConfigConstants.MEDIA_TEST_APP_THUMBNAIL);
        getSpectatioUiUtil().clickAndWait(mediaThumbnailIconObject);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isMediaAppOpenAndTrackPlaying(String track) {
        boolean mediAppOpenStatus = false;
        if (mAppGridHelper
                .get()
                .checkPackageInForeground(AutomotiveConfigConstants.RADIO_PACKAGE)) {
            if (getRadioStationName().contains(track.substring(0, 4)) && isPlaying()) {
                mediAppOpenStatus = true;
            }
        } else {
            if (getMediaTrackName().equals(track) && isPlaying()) {
                mediAppOpenStatus = true;
            }
        }
        minimizeNowPlaying();
        return mediAppOpenStatus;
    }

    /** {@inheritDoc} */
    @Override
    public String getRadioStationName() {
        String stationName;
        BySelector stationNameSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.RADIO_STATION_NAME);
        UiObject2 stationNameTextPlayback = getSpectatioUiUtil().findUiObject(stationNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        stationNameTextPlayback, AutomotiveConfigConstants.RADIO_STATION_NAME);
        stationName = stationNameTextPlayback.getText();
        return stationName;
    }

    /** {@inheritDoc} */
    @Override
    public void openRadioAppAndPlayGivenStation(String media) {
        mAppGridHelper.get().open();
        mAppGridHelper.get().openApp(RADIO_APP);
        navigateMediaAppCategories(AutomotiveConfigConstants.BROWSE_RADIO_CATEGORY);
        selectMediaTrack(media);
        exit();
    }

    /** {@inheritDoc} */
    @Override
    public String getMediaCardSongAuthorName() {
        BySelector mediaCardSongAuthorNameSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_SONG_AUTHOR_NAME);
        UiObject2 mediaCardSongAuthorName =
                getSpectatioUiUtil().findUiObject(mediaCardSongAuthorNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        mediaCardSongAuthorName,
                        AutomotiveConfigConstants.MEDIA_CARD_SONG_AUTHOR_NAME);
        return mediaCardSongAuthorName.getText().trim();
    }

    /** {@inheritDoc} */
    @Override
    public boolean isMediaCardPreviousButtonDisplaying() {
        BySelector mediaCardPreviousButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_PREVIOUS_BUTTON);
        UiObject2 mediaCardPreviousButton =
                getSpectatioUiUtil().findUiObject(mediaCardPreviousButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        mediaCardPreviousButton,
                        AutomotiveConfigConstants.MEDIA_CARD_PREVIOUS_BUTTON);
        return mediaCardPreviousButton != null;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isMediaCardPauseButtonDisplaying() {
        BySelector mediaCardPauseButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_PAUSE_BUTTON);
        UiObject2 mediaCardPauseButton =
                getSpectatioUiUtil().findUiObject(mediaCardPauseButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        mediaCardPauseButton, AutomotiveConfigConstants.MEDIA_CARD_PAUSE_BUTTON);
        return mediaCardPauseButton != null;
    }

    @Override
    public void clickContactsContinueButton() {
        BySelector continueBtnSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.CONTACTS_ALLOW_CONTINUE_BUTTON);

        if (getSpectatioUiUtil().hasUiElement(continueBtnSelector)) {
            UiObject2 continueBtnObject = getSpectatioUiUtil().findUiObject(continueBtnSelector);
            getSpectatioUiUtil().clickAndWait(continueBtnObject);
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean isMediaCardNextButtonDisplaying() {
        BySelector mediaCardNextButtonSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_NEXT_BUTTON);
        UiObject2 mediaCardNextButton =
                getSpectatioUiUtil().findUiObject(mediaCardNextButtonSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        mediaCardNextButton, AutomotiveConfigConstants.MEDIA_CARD_NEXT_BUTTON);
        return mediaCardNextButton != null;
    }

    /** {@inheritDoc} */
    @Override
    public void closeMediaCardPlayList() {
        BySelector playListSliderSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.PLAYS_LIST_SLIDER);
        UiObject2 playListSlider = getSpectatioUiUtil().findUiObject(playListSliderSelector);
        getSpectatioUiUtil()
                .validateUiObject(playListSlider, AutomotiveConfigConstants.PLAYS_LIST_SLIDER);
        getSpectatioUiUtil().clickAndWait(playListSlider);
    }

    /** {@inheritDoc} */
    @Override
    public void openMediaAppAndPlayGivenSong(String appName, String media) {
        mAppGridHelper.get().open();
        mAppGridHelper.get().openApp(appName);
        selectMediaTrack(media);
    }

    /** {@inheritDoc} */
    @Override
    public void openNewsAppAndPlayGivenChannel(String media) {
        mAppGridHelper.get().open();
        mAppGridHelper.get().openApp(NEWS_APP);
        selectMediaTrack(media);
    }

    /** {@inheritDoc} */
    @Override
    public void openMediaCardPlayList() {
        BySelector playlistIcon =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_PLAY_LIST_BUTTON);
        UiObject2 playlistIconObject = getSpectatioUiUtil().findUiObject(playlistIcon);
        getSpectatioUiUtil().clickAndWait(playlistIconObject);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isQueueListDisplayed() {
        BySelector queueListSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_QUEUE_LIST);
        UiObject2 queueList = getSpectatioUiUtil().findUiObject(queueListSelector);
        return queueList != null;
    }

    /** {@inheritDoc} */
    @Override
    public String getPlayingSongInMediaCard() {
        BySelector mediaCardSongSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.TRACK_NAME_HOME_SCREEN);
        UiObject2 mediaCardSong = getSpectatioUiUtil().findUiObject(mediaCardSongSelector);
        return mediaCardSong.getText();
    }

    /** {@inheritDoc} */
    @Override
    public void selectNewsTrack(String... menuOptions) {
        for (String option : menuOptions) {
            UiObject2 newsTrack = getSpectatioUiUtil().waitForUiObject(By.text(option));
            getSpectatioUiUtil()
                    .validateUiObject(newsTrack, String.format("news track: %s", option));
            getSpectatioUiUtil().clickAndWait(newsTrack);
            getSpectatioUiUtil().waitForIdle();
        }
    }

    /** {@inheritDoc} */
    @Override
    public void openMediaSource() {
        UiObject2 mediaSourceObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.MEDIA_SOURCE_BUTTON));
        getSpectatioUiUtil()
                .validateUiObject(mediaSourceObject, String.format("Media Source is not Open"));
        getSpectatioUiUtil().clickAndWait(mediaSourceObject);
        getSpectatioUiUtil()
                .waitForText("Media Source", WAIT_MS, SpectatioUiUtil.TextMatchType.CONTAINS);
    }

    /** {@inheritDoc} */
    @Override
    public void closeMediaSource() {
        UiObject2 mediaSourceObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.MEDIA_SOURCE_BUTTON));
        getSpectatioUiUtil()
                .validateUiObject(mediaSourceObject, "Media Source button is not found");
        getSpectatioUiUtil().clickAndWait(mediaSourceObject);
    }

    /** {@inheritDoc} */
    @Override
    public void openNewsAppFromMediaSource() {
        UiObject2 openNewsObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.MEDIA_SOURCE_NEWS_BUTTON));
        getSpectatioUiUtil()
                .validateUiObject(
                        openNewsObject,
                        String.format("Open News Button in Media Source is not displayed"));
        getSpectatioUiUtil().clickAndWait(openNewsObject);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isRadioDisplayedInMediaSourceHistory() {
        BySelector newsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_SOURCE_RADIO_BUTTON);
        return getSpectatioUiUtil().hasUiElement(newsSelector);
    }

    /** {@inheritDoc} */
    @Override
    public String getRadioChannelNameFromMediaSourceHistory() {
        UiObject2 mediaSourceHistoryParentObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.MEDIA_SOURCE_HISTORY_RADIO));
        BySelector radioChannelNameSelector =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.MEDIA_SOURCE_HISTORY_ACTIVE_TITTLE);
        UiObject2 radioChannelNameObject =
                getSpectatioUiUtil()
                        .findUiObjectInGivenElement(
                                mediaSourceHistoryParentObject, radioChannelNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        radioChannelNameObject,
                        String.format("Radio in Media Source is not displayed"));
        String radioChannelName = getSpectatioUiUtil().getTextForUiElement(radioChannelNameObject);
        if (radioChannelName != null) {
            return radioChannelName;
        } else {
            throw new IllegalArgumentException("Radio Channel Name is not displayed");
        }
    }

    /** {@inheritDoc} */
    @Override
    public void clickOnTestMediaAppSongFromMediaSource() {
        UiObject2 testMediaSongObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.MEDIA_SOURCE_TEST_MEDIA_BUTTON));
        getSpectatioUiUtil()
                .validateUiObject(
                        testMediaSongObject,
                        String.format("Test Media App in Media Source is not displayed"));
        getSpectatioUiUtil().clickAndWait(testMediaSongObject);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isTestMediaAppDisplayedInMediaSourceHistory() {
        BySelector newsSelector =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_SOURCE_TEST_MEDIA_BUTTON);
        return getSpectatioUiUtil().hasUiElement(newsSelector);
    }

    /** {@inheritDoc} */
    @Override
    public String getTestMediaAppSongNameFromMediaSourceHistory() {
        UiObject2 mediaSourceHistoryParentObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants
                                                .MEDIA_SOURCE_HISTORY_TEST_MEDIA_APP));
        BySelector songNameSelector =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.MEDIA_SOURCE_HISTORY_ACTIVE_TITTLE);
        UiObject2 songNameObject =
                getSpectatioUiUtil()
                        .findUiObjectInGivenElement(
                                mediaSourceHistoryParentObject, songNameSelector);
        getSpectatioUiUtil()
                .validateUiObject(
                        songNameObject,
                        String.format("Test Media Song in Media Source is not displayed"));
        String songName = getSpectatioUiUtil().getTextForUiElement(songNameObject);
        if (songName != null) {
            return songName;
        } else {
            throw new IllegalArgumentException("Song Name is not displayed");
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean isTestMediaAppSongNameDisplayedOnMediaCard(String defaultSongName) {
        UiObject2 songObject =
                getSpectatioUiUtil()
                        .waitForUiObject(
                                getUiElementFromConfig(
                                        AutomotiveConfigConstants.MEDIA_CARD_SONG_TITLE));
        getSpectatioUiUtil()
                .validateUiObject(
                        songObject,
                        String.format("Test Media Song in Media Card is not displayed"));
        String songName = getSpectatioUiUtil().getTextForUiElement(songObject);
        return (songName != null && songName.equals(defaultSongName));
    }

    /** {@inheritDoc} */
    @Override
    public void clickOnThreeDotButtonMediaCard() {
        BySelector threedotbutton =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_THREE_DOT_BUTTON);
        UiObject2 threedotbuttonObject = getSpectatioUiUtil().findUiObject(threedotbutton);
        getSpectatioUiUtil().clickAndWait(threedotbuttonObject);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isExtendedMenuDisplayedOnMediaCard() {
        BySelector extendedmenu =
                getUiElementFromConfig(AutomotiveConfigConstants.MEDIA_CARD_EXTENDED_MENU);
        getSpectatioUiUtil().waitForUiObject(extendedmenu, WAIT_MS);
        return getSpectatioUiUtil().hasUiElement(extendedmenu);
    }

    /** {@inheritDoc} */
    @Override
    public void closeExtendedMenu() {
        BySelector extendedmenuclose =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.MEDIA_CARD_EXTENDED_MENU_CLOSE_BUTTON);
        UiObject2 extendedmenucloseObject = getSpectatioUiUtil().findUiObject(extendedmenuclose);
        getSpectatioUiUtil().clickAndWait(extendedmenucloseObject);
    }

    /** {@inheritDoc} */
    @Override
    public void stopMediaApp() {
        executeWorkflow(AutomotiveConfigConstants.KILL_MEDIA_APP);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isExtendedMenuCloseButtonDisplayed() {
        BySelector extendedMenuCloseBtn =
                getUiElementFromConfig(
                        AutomotiveConfigConstants.MEDIA_CARD_EXTENDED_MENU_CLOSE_BUTTON);
        return getSpectatioUiUtil().hasUiElement(extendedMenuCloseBtn);
    }
}
