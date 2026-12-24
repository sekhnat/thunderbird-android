package net.thunderbird.core.preference.interaction

import net.thunderbird.core.common.action.SwipeAction
import net.thunderbird.core.common.action.SwipeActions

const val INTERACTION_SETTINGS_DEFAULT_USE_VOLUME_KEYS_NAVIGATION = false
val INTERACTION_SETTINGS_DEFAULT_MESSAGE_VIEW_POST_REMOVE_NAVIGATION = PostRemoveNavigation.ReturnToMessageList.name
val INTERACTION_SETTINGS_DEFAULT_MESSAGE_VIEW_POST_MARK_AS_UNREAD_NAVIGATION =
    PostMarkAsUnreadNavigation.ReturnToMessageList
val INTERACTION_SETTINGS_DEFAULT_SWIPE_ACTION = SwipeActions(
    leftAction = SwipeAction.ToggleRead,
    rightAction = SwipeAction.ToggleSelection,
)
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_DELETE = false
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_DELETE_STARRED = false
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_DELETE_FROM_NOTIFICATION = true
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_SPAM = false
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_DISCARD_MESSAGE = true
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_MARK_ALL_READ = true
const val INTERACTION_SETTINGS_DEFAULT_CONFIRM_MISSING_ATTACHMENT = true
const val INTERACTION_SETTINGS_DEFAULT_SEND_DELAY_SECONDS = 10
const val INTERACTION_SETTINGS_MAX_SEND_DELAY_SECONDS = 30 * 60
const val INTERACTION_SETTINGS_DEFAULT_COMPOSE_FONT = ""
const val INTERACTION_SETTINGS_DEFAULT_COMPOSE_FONT_SIZE = 0
const val INTERACTION_SETTINGS_MAX_COMPOSE_FONT_SIZE = 36

/**
 * @property isConfirmMissingAttachment Whether to ask before sending a message that mentions an attachment without
 *   having one.
 * @property sendDelaySeconds How long messages wait before they are sent, so that can be undone.
 * @property composeFont The name of the font used for new messages, or an empty string to not set one.
 * @property composeFontSize The font size used for new messages in points, or `0` to not set one.
 */
data class InteractionSettings(
    val useVolumeKeysForNavigation: Boolean = INTERACTION_SETTINGS_DEFAULT_USE_VOLUME_KEYS_NAVIGATION,
    val messageViewPostRemoveNavigation: String = INTERACTION_SETTINGS_DEFAULT_MESSAGE_VIEW_POST_REMOVE_NAVIGATION,
    val messageViewPostMarkAsUnreadNavigation: PostMarkAsUnreadNavigation =
        INTERACTION_SETTINGS_DEFAULT_MESSAGE_VIEW_POST_MARK_AS_UNREAD_NAVIGATION,
    val swipeActions: SwipeActions = INTERACTION_SETTINGS_DEFAULT_SWIPE_ACTION,
    val isConfirmDelete: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_DELETE,
    val isConfirmDeleteStarred: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_DELETE_STARRED,
    val isConfirmDeleteFromNotification: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_DELETE_FROM_NOTIFICATION,
    val isConfirmSpam: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_SPAM,
    val isConfirmDiscardMessage: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_DISCARD_MESSAGE,
    val isConfirmMarkAllRead: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_MARK_ALL_READ,
    val isConfirmMissingAttachment: Boolean = INTERACTION_SETTINGS_DEFAULT_CONFIRM_MISSING_ATTACHMENT,
    val sendDelaySeconds: Int = INTERACTION_SETTINGS_DEFAULT_SEND_DELAY_SECONDS,
    val composeFont: String = INTERACTION_SETTINGS_DEFAULT_COMPOSE_FONT,
    val composeFontSize: Int = INTERACTION_SETTINGS_DEFAULT_COMPOSE_FONT_SIZE,
)

/**
 * The navigation actions that can be to performed after the user has deleted or moved a message from the message
 * view screen.
 */
enum class PostRemoveNavigation {
    ReturnToMessageList,
    ShowPreviousMessage,
    ShowNextMessage,
}

/**
 * The navigation actions that can be to performed after the user has marked a
 * message as unread from the message view screen.
 */
enum class PostMarkAsUnreadNavigation {
    StayOnCurrentMessage,
    ReturnToMessageList,
}
