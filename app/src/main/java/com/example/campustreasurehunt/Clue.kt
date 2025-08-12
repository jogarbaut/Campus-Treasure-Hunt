package com.example.campustreasurehunt

data class Clue(
    val clueText: String,
    val hintText: String,
    val latitude: Double,
    val longitude: Double,
    val locationInfo: String,
    val isFinal: Boolean
)
