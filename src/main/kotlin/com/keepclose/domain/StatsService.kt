package com.keepclose.domain

import com.keepclose.api.dto.*
import com.keepclose.domain.model.MessageStatus
import com.keepclose.infrastructure.database.Messages
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greaterEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

class StatsService {
    private val logger = LoggerFactory.getLogger(StatsService::class.java)

    fun getOverview(): StatsOverview {
        return transaction {
            val now = LocalDate.now()
            val todayStart = now.atStartOfDay()
            val weekStart = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay()
            val monthStart = now.withDayOfMonth(1).atStartOfDay()

            val messagesToday = Messages.select(Messages.createdAt greaterEq todayStart).count()
            val messagesThisWeek = Messages.select(Messages.createdAt greaterEq weekStart).count()
            val messagesThisMonth = Messages.select(Messages.createdAt greaterEq monthStart).count()
            val messagesTotal = Messages.selectAll().count()

            // Delivery rate: % of DELIVERED+ / total sent (excluding QUEUED)
            val sentMessages = Messages.select(
                Messages.status neq MessageStatus.QUEUED
            ).count()

            val deliveredMessages = Messages.select(
                (Messages.status eq MessageStatus.DELIVERED) or
                        (Messages.status eq MessageStatus.READ)
            ).count()

            val deliveryRate = if (sentMessages > 0) {
                (deliveredMessages.toDouble() / sentMessages.toDouble()) * 100
            } else 0.0

            // Read rate: % of READ / total delivered
            val readMessages = Messages.select(
                Messages.status eq MessageStatus.READ
            ).count()

            val readRate = if (deliveredMessages > 0) {
                (readMessages.toDouble() / deliveredMessages.toDouble()) * 100
            } else 0.0

            // Unique contacts
            val totalContacts = Messages.slice(Messages.recipientPhone)
                .selectAll()
                .withDistinct()
                .count()

            StatsOverview(
                messagesToday = messagesToday,
                messagesThisWeek = messagesThisWeek,
                messagesThisMonth = messagesThisMonth,
                messagesTotal = messagesTotal,
                deliveryRate = "%.1f".format(deliveryRate).toDouble(),
                readRate = "%.1f".format(readRate).toDouble(),
                totalContacts = totalContacts
            )
        }
    }

    fun getMessagesByPeriod(
        granularity: String,
        dateFrom: LocalDate?,
        dateTo: LocalDate?
    ): MessagesByPeriod {
        return transaction {
            val format = when (granularity) {
                "week" -> "%Y-W%W"
                "month" -> "%Y-%m"
                else -> "%Y-%m-%d" // day
            }

            val dateExpr = CustomStringFunction(
                "strftime",
                VarCharColumnType(),
                stringLiteral(format),
                Messages.createdAt
            )

            val countExpr = Messages.id.count()

            var query = Messages.slice(dateExpr, countExpr)
                .selectAll()

            if (dateFrom != null) {
                query = query.andWhere { Messages.createdAt greaterEq dateFrom.atStartOfDay() }
            }
            if (dateTo != null) {
                query = query.andWhere { Messages.createdAt lessEq dateTo.atTime(LocalTime.MAX) }
            }

            val results = query
                .groupBy(dateExpr)
                .orderBy(dateExpr)
                .map { row ->
                    PeriodCount(
                        period = row[dateExpr] ?: "",
                        count = row[countExpr]
                    )
                }

            MessagesByPeriod(data = results)
        }
    }

    fun getMessagesByType(dateFrom: LocalDate?, dateTo: LocalDate?): MessagesByType {
        return transaction {
            val countExpr = Messages.id.count()

            var query = Messages.slice(Messages.type, countExpr)
                .selectAll()

            if (dateFrom != null) {
                query = query.andWhere { Messages.createdAt greaterEq dateFrom.atStartOfDay() }
            }
            if (dateTo != null) {
                query = query.andWhere { Messages.createdAt lessEq dateTo.atTime(LocalTime.MAX) }
            }

            val results = query
                .groupBy(Messages.type)
                .map { row ->
                    TypeCount(
                        type = row[Messages.type].name,
                        count = row[countExpr]
                    )
                }

            MessagesByType(data = results)
        }
    }

    fun getDeliveryStats(
        granularity: String,
        dateFrom: LocalDate?,
        dateTo: LocalDate?
    ): DeliveryStats {
        return transaction {
            val format = when (granularity) {
                "week" -> "%Y-W%W"
                "month" -> "%Y-%m"
                else -> "%Y-%m-%d"
            }

            // Use raw SQL for CASE WHEN aggregation which is cleaner in SQLite
            val whereClause = buildString {
                append("WHERE 1=1")
                if (dateFrom != null) {
                    append(" AND created_at >= '${dateFrom.atStartOfDay()}'")
                }
                if (dateTo != null) {
                    append(" AND created_at <= '${dateTo.atTime(LocalTime.MAX)}'")
                }
            }

            val sql = """
                SELECT strftime('$format', created_at) as period,
                       SUM(CASE WHEN status IN ('SENT','DELIVERED','READ') THEN 1 ELSE 0 END) as sent_count,
                       SUM(CASE WHEN status IN ('DELIVERED','READ') THEN 1 ELSE 0 END) as delivered_count,
                       SUM(CASE WHEN status = 'READ' THEN 1 ELSE 0 END) as read_count
                FROM messages
                $whereClause
                GROUP BY period
                ORDER BY period
            """.trimIndent()

            val results = mutableListOf<DeliveryPeriod>()
            val conn = TransactionManager.current().connection
            val stmt = conn.prepareStatement(sql, false)
            val rs = stmt.executeQuery()

            while (rs.next()) {
                val period = rs.getString(1) ?: ""
                val sent = rs.getLong(2)
                val delivered = rs.getLong(3)
                val read = rs.getLong(4)

                val deliveryRate = if (sent > 0) (delivered.toDouble() / sent * 100) else 0.0
                val readRate = if (delivered > 0) (read.toDouble() / delivered * 100) else 0.0

                results.add(
                    DeliveryPeriod(
                        period = period,
                        sent = sent,
                        delivered = delivered,
                        read = read,
                        deliveryRate = "%.1f".format(deliveryRate).toDouble(),
                        readRate = "%.1f".format(readRate).toDouble()
                    )
                )
            }

            DeliveryStats(data = results)
        }
    }
}
