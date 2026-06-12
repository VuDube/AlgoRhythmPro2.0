package com.example.data

import com.example.AlgoApplication
import com.example.model.UserDiscovery
import kotlinx.coroutines.flow.Flow

class DiscoveryRepository {
    
    private fun activeDao(): DiscoveryDao {
        return AlgoApplication.instance.database.discoveryDao()
    }

    val allDiscoveries: Flow<List<UserDiscovery>>
        get() = activeDao().getAllDiscoveries()

    suspend fun insert(discovery: UserDiscovery) {
        activeDao().insertDiscovery(discovery)
    }

    suspend fun deleteById(id: Int) {
        activeDao().deleteDiscoveryById(id)
    }
}
