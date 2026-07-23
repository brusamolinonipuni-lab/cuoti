package com.example.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Converters
import com.example.data.GeminiRepository
import com.example.model.MistakeEntity
import com.example.model.VariantQuestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val mistakeDao = db.mistakeDao()
    private val repository = GeminiRepository(application)
    private val converters = Converters()

    // Navigation Tab (0: 错题识别, 1: 错题本)
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    // --- Recognition Screen State ---
    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    private val _editableOriginalText = MutableStateFlow("")
    val editableOriginalText: StateFlow<String> = _editableOriginalText.asStateFlow()

    private val _selectedSubject = MutableStateFlow("数学")
    val selectedSubject: StateFlow<String> = _selectedSubject.asStateFlow()

    private val _editableKnowledgePoint = MutableStateFlow("")
    val editableKnowledgePoint: StateFlow<String> = _editableKnowledgePoint.asStateFlow()

    private val _wrongAnalysisText = MutableStateFlow("")
    val wrongAnalysisText: StateFlow<String> = _wrongAnalysisText.asStateFlow()

    private val _generatedVariants = MutableStateFlow<List<VariantQuestion>>(emptyList())
    val generatedVariants: StateFlow<List<VariantQuestion>> = _generatedVariants.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // --- Error Bank State ---
    private val _subjectFilter = MutableStateFlow("全部")
    val subjectFilter: StateFlow<String> = _subjectFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isMultiSelectMode = MutableStateFlow(false)
    val isMultiSelectMode: StateFlow<Boolean> = _isMultiSelectMode.asStateFlow()

    private val _selectedMistakeIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedMistakeIds: StateFlow<Set<Long>> = _selectedMistakeIds.asStateFlow()

    private val _showPrintPreviewDialog = MutableStateFlow(false)
    val showPrintPreviewDialog: StateFlow<Boolean> = _showPrintPreviewDialog.asStateFlow()

    val rawMistakes: StateFlow<List<MistakeEntity>> = mistakeDao.getAllMistakes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val filteredMistakes: StateFlow<List<MistakeEntity>> = combine(
        rawMistakes,
        _subjectFilter,
        _searchQuery
    ) { mistakes, filter, query ->
        mistakes.filter { item ->
            val matchesSubject = filter == "全部" || item.subject == filter
            val matchesQuery = query.isBlank() ||
                    item.originalQuestion.contains(query, ignoreCase = true) ||
                    item.knowledgePoint.contains(query, ignoreCase = true)
            matchesSubject && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun selectTab(index: Int) {
        _selectedTab.value = index
    }

    fun setSelectedImage(uri: Uri?) {
        _selectedImageUri.value = uri
        if (uri != null) {
            triggerAnalysisAndGeneration()
        }
    }

    fun setSubject(subject: String) {
        _selectedSubject.value = subject
    }

    fun updateOriginalText(text: String) {
        _editableOriginalText.value = text
    }

    fun updateKnowledgePoint(kp: String) {
        _editableKnowledgePoint.value = kp
    }

    fun setSubjectFilter(subject: String) {
        _subjectFilter.value = subject
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleMultiSelectMode() {
        val next = !_isMultiSelectMode.value
        _isMultiSelectMode.value = next
        if (!next) {
            _selectedMistakeIds.value = emptySet()
        }
    }

    fun toggleSelectMistake(id: Long) {
        val current = _selectedMistakeIds.value.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        _selectedMistakeIds.value = current
    }

    fun toggleSelectAll(list: List<MistakeEntity>) {
        if (_selectedMistakeIds.value.size == list.size && list.isNotEmpty()) {
            _selectedMistakeIds.value = emptySet()
        } else {
            _selectedMistakeIds.value = list.map { it.id }.toSet()
        }
    }

    fun setShowPrintPreview(show: Boolean) {
        _showPrintPreviewDialog.value = show
    }

    fun triggerAnalysisAndGeneration() {
        viewModelScope.launch {
            _isAnalyzing.value = true
            _statusMessage.value = "AI 正在识别错题内容并推导知识点..."

            val res = repository.analyzeAndGenerate(
                imageUri = _selectedImageUri.value,
                manualText = _editableOriginalText.value,
                selectedSubject = _selectedSubject.value
            )

            _editableOriginalText.value = res.originalQuestionText
            _selectedSubject.value = res.subject
            _editableKnowledgePoint.value = res.knowledgePoint
            _wrongAnalysisText.value = res.wrongAnalysis
            _generatedVariants.value = res.variants

            _isAnalyzing.value = false
            _statusMessage.value = null
        }
    }

    fun saveCurrentMistakeToBank() {
        val origText = _editableOriginalText.value
        val kp = _editableKnowledgePoint.value
        val subject = _selectedSubject.value
        val variants = _generatedVariants.value

        if (origText.isBlank() && variants.isEmpty()) {
            Toast.makeText(getApplication(), "请先进行错题识别或生成变式题", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch {
            val entity = MistakeEntity(
                subject = subject.ifBlank { "综合" },
                knowledgePoint = kp.ifBlank { "常规考点" },
                originalQuestion = origText.ifBlank { "未填写原题" },
                imageUri = _selectedImageUri.value?.toString(),
                wrongAnalysis = _wrongAnalysisText.value,
                variantsJson = converters.fromVariantList(variants)
            )

            mistakeDao.insertMistake(entity)
            Toast.makeText(getApplication(), "已存入错题本！", Toast.LENGTH_SHORT).show()

            // Navigate to Error Bank tab
            _selectedTab.value = 1
        }
    }

    fun deleteMistake(entity: MistakeEntity) {
        viewModelScope.launch {
            mistakeDao.deleteMistake(entity)
            Toast.makeText(getApplication(), "已删除错题记录", Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteSelectedMistakes() {
        val ids = _selectedMistakeIds.value.toList()
        if (ids.isEmpty()) return

        viewModelScope.launch {
            mistakeDao.deleteMistakesByIds(ids)
            _selectedMistakeIds.value = emptySet()
            _isMultiSelectMode.value = false
            Toast.makeText(getApplication(), "已批量删除选中的错题", Toast.LENGTH_SHORT).show()
        }
    }

    fun loadPresetSample(presetName: String) {
        when (presetName) {
            "数学" -> {
                _selectedSubject.value = "数学"
                _editableOriginalText.value = "已知二次函数 y = x² - (k+1)x + k 的图像与 x 轴交于 A, B 两点，若线段 AB 长度为 3，求实数 k 的值。"
                _selectedImageUri.value = null
            }
            "物理" -> {
                _selectedSubject.value = "物理"
                _editableOriginalText.value = "质量 m=2kg 的小球系于长 L=1m 的轻绳一端，在竖直平面内做圆周运动。若小球恰好能通过最高点，求最高点时的速度 v 及绳子拉力。"
                _selectedImageUri.value = null
            }
            "英语" -> {
                _selectedSubject.value = "英语"
                _editableOriginalText.value = "The news ____ our team won the championship spread quickly throughout the entire school. (A) which (B) that (C) where (D) what"
                _selectedImageUri.value = null
            }
        }
        triggerAnalysisAndGeneration()
    }
}
