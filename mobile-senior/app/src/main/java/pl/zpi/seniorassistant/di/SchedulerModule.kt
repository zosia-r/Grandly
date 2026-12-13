package pl.zpi.seniorassistant.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pl.zpi.seniorassistant.data.repository.VoiceUploadScheduler
import pl.zpi.seniorassistant.data.sync.WorkManagerVoiceUploadScheduler

@Module
@InstallIn(SingletonComponent::class)
abstract class SchedulerModule {

    @Binds
    abstract fun bindVoiceUploadScheduler(impl: WorkManagerVoiceUploadScheduler): VoiceUploadScheduler
}
