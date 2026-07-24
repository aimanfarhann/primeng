package com.sakai.backend.dashboard;

/**
 * Aggregate figures rendered by the dashboard stat cards.
 */
public record DashboardStats(
        long orders,
        long newOrders,
        double revenue,
        double revenueGrowthPercent,
        long customers,
        long newCustomers,
        long comments,
        long respondedComments) {
}
