package uk.supersort.returns

import java.util.UUID

/** Reasons a driver can pick. Placeholder list: tell me the real ones and I'll replace it. */
val ReturnReasons = listOf(
    "Customer not home",
    "Refused by customer",
    "Damaged",
    "Wrong address",
    "No access to property",
    "Missing / wrong item",
    "Other",
)

data class ReturnedParcel(
    val id: String = UUID.randomUUID().toString(),
    val barcode: String,
    val format: String,
    val photoPath: String?,
    val reason: String,
    val comment: String,
    val timeMillis: Long = System.currentTimeMillis(),
)
