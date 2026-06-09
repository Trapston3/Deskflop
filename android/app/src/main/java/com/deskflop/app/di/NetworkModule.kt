package com.deskflop.app.di

import com.deskflop.app.data.network.ConnectionManager
import com.deskflop.app.data.network.INetworkTransport
import com.deskflop.app.data.network.IScreenStreamTransport
import com.deskflop.app.data.network.MockScreenStreamTransport
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that binds network transport abstractions to implementations.
 *
 * Phase 6: [ConnectionManager] is the unified [INetworkTransport] routing and fallback layer.
 * Phase 5: [MockScreenStreamTransport] provides the abstract mirroring interface.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {

    @Binds
    @Singleton
    abstract fun bindNetworkTransport(impl: ConnectionManager): INetworkTransport

    @Binds
    @Singleton
    abstract fun bindScreenStreamTransport(impl: MockScreenStreamTransport): IScreenStreamTransport
}

