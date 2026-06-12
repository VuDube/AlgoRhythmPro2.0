package com.example.data

import com.example.model.UserDiscovery
import kotlinx.coroutines.flow.Flow

class DiscoveryRepository(private val discoveryDao: DiscoveryDao) {
    val allDiscoveries: Flow<List<UserDiscovery>> = discoveryDao.getAllDiscoveries()

    suspend fun insert(discovery: UserDiscovery) = discoveryDao.insertDiscovery(discovery)

    suspend fun deleteById(id: Int) = discoveryDao.deleteDiscoveryById(id)
}
