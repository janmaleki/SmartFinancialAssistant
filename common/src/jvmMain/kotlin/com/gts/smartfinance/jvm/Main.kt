package com.gts.smartfinance.jvm

import com.gts.smartfinance.common.di.initKoin
import com.gts.smartfinance.common.remote.PeopleInSpaceApi

suspend fun main() {
    val koin = initKoin(enableNetworkLogs = true).koin
    val api = koin.get<PeopleInSpaceApi>()
    println(api.fetchPeople())
}
