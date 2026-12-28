package com.example

import android.app.Application
import com.example.data.db.BeeSurfDatabase
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.repository.BeeSurfRepository
import com.example.downloads.DownloadManagerEngine
import com.example.engine.AdFilterEngine
import com.example.network.SecureDns
import com.example.wallet.Web3KeyVault
import com.example.wallet.Web3RpcClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class BeeSurfApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var database: BeeSurfDatabase
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var repository: BeeSurfRepository
        private set
    lateinit var adFilterEngine: AdFilterEngine
        private set
    lateinit var downloadManager: DownloadManagerEngine
        private set
    lateinit var web3KeyVault: Web3KeyVault
        private set
    lateinit var web3RpcClient: Web3RpcClient
        private set

    override fun onCreate() {
        super.onCreate()
        database = BeeSurfDatabase.getInstance(this)
        preferencesRepository = UserPreferencesRepository(this)
        repository = BeeSurfRepository(database, preferencesRepository)
        adFilterEngine = AdFilterEngine()
        downloadManager = DownloadManagerEngine(this, repository)
        web3KeyVault = Web3KeyVault(this)
        web3RpcClient = Web3RpcClient()

        appScope.launch {
            preferencesRepository.preferencesFlow
                .map { it.dohProviderId }
                .distinctUntilChanged()
                .collect { SecureDns.apply(this@BeeSurfApplication, it) }
        }
    }
}
