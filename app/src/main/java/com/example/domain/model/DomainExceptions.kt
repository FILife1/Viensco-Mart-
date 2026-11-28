package com.example.domain.model

class InsufficientStockException(
    val productName: String,
    val availableQty: Int,
    val requestedQty: Int
) : IllegalStateException(
    "Insufficient stock for $productName (available: $availableQty, requested: $requestedQty)"
)

class UnauthorizedActionException(message: String) : SecurityException(message)

class ValidationException(message: String) : IllegalArgumentException(message)
