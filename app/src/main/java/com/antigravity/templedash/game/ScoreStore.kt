package com.antigravity.templedash.game

import android.content.Context

class ScoreStore(context: Context) {
    private val prefs = context.getSharedPreferences("temple_dash_scores", Context.MODE_PRIVATE)

    fun load(): HighScores = HighScores(
        bestScore = prefs.getInt(KEY_BEST_SCORE, 0),
        bestDistance = prefs.getInt(KEY_BEST_DISTANCE, 0),
        totalCoins = prefs.getInt(KEY_TOTAL_COINS, 0)
    )

    fun recordRun(score: Int, distance: Int, coinsCollected: Int): Pair<HighScores, Boolean> {
        val prev = load()
        val isNewBest = score > prev.bestScore
        val updated = HighScores(
            bestScore = maxOf(prev.bestScore, score),
            bestDistance = maxOf(prev.bestDistance, distance),
            totalCoins = prev.totalCoins + coinsCollected
        )
        prefs.edit()
            .putInt(KEY_BEST_SCORE, updated.bestScore)
            .putInt(KEY_BEST_DISTANCE, updated.bestDistance)
            .putInt(KEY_TOTAL_COINS, updated.totalCoins)
            .apply()
        return updated to isNewBest
    }

    private companion object {
        const val KEY_BEST_SCORE = "best_score"
        const val KEY_BEST_DISTANCE = "best_distance"
        const val KEY_TOTAL_COINS = "total_coins"
    }
}
