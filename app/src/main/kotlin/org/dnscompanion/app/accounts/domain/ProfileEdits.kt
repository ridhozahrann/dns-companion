// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.accounts.domain

enum class ProfileAction {
    CREATE,
    RENAME,
    DELETE,
    LEAVE,
    ;

    fun permits(role: ProfileRole): Boolean =
        when (this) {
            CREATE -> true
            RENAME, DELETE -> role == ProfileRole.OWNER
            LEAVE -> role == ProfileRole.EDITOR || role == ProfileRole.VIEWER
        }
}

sealed interface ProfileEdit {
    val accountId: AccountId
    val scope: ProfileScope?
    val action: ProfileAction

    data class Create(
        override val accountId: AccountId,
        val name: String?,
    ) : ProfileEdit {
        override val scope = null
        override val action = ProfileAction.CREATE
    }

    data class Rename(
        override val scope: ProfileScope,
        val name: String?,
    ) : ProfileEdit {
        override val accountId get() = scope.accountId
        override val action = ProfileAction.RENAME
    }

    data class Remove(
        override val scope: ProfileScope,
        val leave: Boolean,
    ) : ProfileEdit {
        override val accountId get() = scope.accountId
        override val action get() = if (leave) ProfileAction.LEAVE else ProfileAction.DELETE
    }
}

data class ProfileEditReview(
    val edit: ProfileEdit,
    val accountLabel: String,
    val target: ProfileRef?,
    val snapshot: ProfileConfiguration?,
)

data class ProfileEditResult(
    val verified: Boolean,
    val profiles: ProfileList?,
    val selectionCleared: Boolean = false,
    val localSelectionError: Boolean = false,
)

class ManageProfiles(
    private val repository: AccountRepository,
) {
    fun name(input: String): String? {
        val name = input.trim()
        if (name.codePointCount(0, name.length) > 255 || name.any(Char::isISOControl)) {
            throw AccountFailure(AccountError.PROFILE_NAME_INVALID)
        }
        return name.ifEmpty { null }
    }

    suspend fun prepare(edit: ProfileEdit): ProfileEditReview = repository.prepareProfileEdit(edit)

    suspend fun apply(review: ProfileEditReview): ProfileEditResult = repository.applyProfileEdit(review)
}
