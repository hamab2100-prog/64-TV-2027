package com.example.data

import java.io.Serializable

data class MatchPrediction(
    val homeProb: Int = 45,
    val drawProb: Int = 25,
    val awayProb: Int = 30,
    val commentary: String = "تحليل وتوقعات ذكية مبنية على الأداء التاريخي للفريقين في البطولات السابقة."
) : Serializable
