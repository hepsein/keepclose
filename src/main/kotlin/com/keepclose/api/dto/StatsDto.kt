package com.keepclose.api.dto

import kotlinx.serialization.Serializable

@Serializable
data class StatsOverview(
    val messagesToday: Long,
    val messagesThisWeek: Long,
    val messagesThisMonth: Long,
    val messagesTotal: Long,
    val deliveryRate: Double,
    val readRate: Double,
    val totalContacts: Long
)

@Serializable
data class MessagesByPeriod(
    val data: List<PeriodCount>
)

@Serializable
data class PeriodCount(
    val period: String,
    val count: Long
)

@Serializable
data class MessagesByType(
    val data: List<TypeCount>
)

@Serializable
data class TypeCount(
    val type: String,
    val count: Long
)

@Serializable
data class DeliveryStats(
    val data: List<DeliveryPeriod>
)

@Serializable
data class DeliveryPeriod(
    val period: String,
    val sent: Long,
    val delivered: Long,
    val read: Long,
    val deliveryRate: Double,
    val readRate: Double
)
