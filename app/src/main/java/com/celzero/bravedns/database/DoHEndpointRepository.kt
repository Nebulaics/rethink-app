package com.celzero.bravedns.database

import androidx.lifecycle.LiveData
import androidx.room.Transaction

class DoHEndpointRepository(private val doHEndpointDAO: DoHEndpointDAO) {

    @Transaction
    suspend fun update(doHEndpoint: DoHEndpoint) {
        doHEndpointDAO.removeConnectionStatus()
        doHEndpointDAO.update(doHEndpoint)
    }

    suspend fun insertAsync(doHEndpoint: DoHEndpoint) {
        doHEndpointDAO.insert(doHEndpoint)
    }

    suspend fun deleteOlderData(date: Long) {
        doHEndpointDAO.deleteOlderData(date)
    }

    suspend fun deleteDoHEndpoint(id: Int) {
        doHEndpointDAO.deleteDoHEndpoint(id)
    }

    suspend fun removeConnectionStatus() {
        doHEndpointDAO.removeConnectionStatus()
    }

    suspend fun getConnectedDoH(): DoHEndpoint? {
        return doHEndpointDAO.getConnectedDoH()
    }

    suspend fun getCount(): Int {
        return doHEndpointDAO.getCount()
    }

    suspend fun getAllDefaultDoHEndpoints(): List<DoHEndpoint> {
        return doHEndpointDAO.getAllDefaultDoHEndpoints()
    }

    fun getDoHEndpointsLiveData(): LiveData<List<DoHEndpoint>> {
        return doHEndpointDAO.getDoHEndpointsLiveData()
    }

    suspend fun getAllDoHEndpoints(): List<DoHEndpoint> {
        return doHEndpointDAO.getAllDoHEndpoints()
    }
}