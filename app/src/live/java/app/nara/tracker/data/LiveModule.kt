package app.nara.tracker.data

import app.nara.tracker.domain.*
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module @InstallIn(SingletonComponent::class)
abstract class LiveModule {
    @Binds abstract fun auth(i: LiveAuth): AuthRepository
    @Binds abstract fun activity(i: LiveActivity): ActivityRepository
    @Binds abstract fun friends(i: LiveFriends): FriendsRepository
    @Binds abstract fun notifications(i: LiveNotifications): NotificationsRepository
    @Binds abstract fun accounts(i: LiveAccounts): AccountsRepository
    @Binds abstract fun privacy(i: LivePrivacy): PrivacyRepository
}
