package ru.nyxsed.combobreaker.feature.backup.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupFiles
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupRepository

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupModule {

    @Binds
    abstract fun bindBackupRepository(impl: RoomBackupRepository): BackupRepository

    @Binds
    abstract fun bindBackupFiles(impl: ContentResolverBackupFiles): BackupFiles
}
