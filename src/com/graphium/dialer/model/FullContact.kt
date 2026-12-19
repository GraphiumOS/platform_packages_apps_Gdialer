package com.graphium.dialer.model

data class ContactDetail(
    val value: String,
    val label: String,
    val icon: Int,
    val type: DetailType
)

enum class DetailType {
    PHONE, EMAIL, ADDRESS
}

data class FullContact(
    val id: String,
    val name: String,
    val photoUri: String?,
    val details: List<ContactDetail>
)
