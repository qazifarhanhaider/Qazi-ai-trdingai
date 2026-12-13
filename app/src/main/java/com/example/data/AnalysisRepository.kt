package com.example.data

import com.example.ai.ChartAnalysisResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AnalysisRepository(private val dao: AnalysisHistoryDao) {
    val historyFlow: Flow<List<ChartAnalysisResult>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun saveResult(result: ChartAnalysisResult): Long {
        return dao.insert(result.toEntity())
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
