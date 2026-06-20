package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.Question
import com.example.data.QuestionRepository
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

// Navigation Tabs
enum class StudyTab(val displayName: String) {
    HOME("முகப்பு"),
    STUDY("பயிற்சி"),
    QUIZ("தேர்வு"),
    INFO("தகவல்")
}

// ViewModel for managing Study state and persistent scores
class StudyViewModel(context: Context) : ViewModel() {
    private val prefs = context.getSharedPreferences("kurinji_prefs", Context.MODE_PRIVATE)

    // Primary States
    private val _currentTab = MutableStateFlow(StudyTab.HOME)
    val currentTab = _currentTab.asStateFlow()

    private val _selectedUnit = MutableStateFlow(0) // 0 means ALL, 1-5 mean Unit 1-5
    val selectedUnit = _selectedUnit.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    // Persistent lists of Mastered and Starred Question IDs
    private val _masteredIds = MutableStateFlow(loadIntSet("mastered_ids"))
    val masteredIds = _masteredIds.asStateFlow()

    private val _starredIds = MutableStateFlow(loadIntSet("starred_ids"))
    val starredIds = _starredIds.asStateFlow()

    // Temporary session states (revealed answers in standard list)
    private val _revealedIds = MutableStateFlow<Set<Int>>(emptySet())
    val revealedIds = _revealedIds.asStateFlow()

    // Interactive Quiz Session States
    private val _quizActive = MutableStateFlow(false)
    val quizActive = _quizActive.asStateFlow()

    private val _quizUnit = MutableStateFlow(0)
    val quizUnit = _quizUnit.asStateFlow()

    private val _quizQuestions = MutableStateFlow<List<Question>>(emptyList())
    val quizQuestions = _quizQuestions.asStateFlow()

    private val _quizCurrentIndex = MutableStateFlow(0)
    val quizCurrentIndex = _quizCurrentIndex.asStateFlow()

    private val _quizCorrectCount = MutableStateFlow(0)
    val quizCorrectCount = _quizCorrectCount.asStateFlow()

    private val _quizRevealed = MutableStateFlow(false)
    val quizRevealed = _quizRevealed.asStateFlow()

    private val _quizFinished = MutableStateFlow(false)
    val quizFinished = _quizFinished.asStateFlow()

    // Change core tab
    fun setTab(tab: StudyTab) {
        _currentTab.value = tab
        if (tab != StudyTab.QUIZ) {
            _quizActive.value = false
        }
    }

    fun selectUnit(unitId: Int) {
        _selectedUnit.value = unitId
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // Toggle showing explanation in the regular list
    fun toggleAnswer(questionId: Int) {
        val current = _revealedIds.value
        if (current.contains(questionId)) {
            _revealedIds.value = current - questionId
        } else {
            _revealedIds.value = current + questionId
        }
    }

    fun revealAllAnswers(questionIds: List<Int>) {
        _revealedIds.value = questionIds.toSet()
    }

    fun hideAllAnswers() {
        _revealedIds.value = emptySet()
    }

    // Toggle Mastered status
    fun toggleMastered(questionId: Int) {
        val current = _masteredIds.value
        val updated = if (current.contains(questionId)) {
            current - questionId
        } else {
            current + questionId
        }
        _masteredIds.value = updated
        saveIntSet("mastered_ids", updated)
    }

    // Toggle Starred status
    fun toggleStarred(questionId: Int) {
        val current = _starredIds.value
        val updated = if (current.contains(questionId)) {
            current - questionId
        } else {
            current + questionId
        }
        _starredIds.value = updated
        saveIntSet("starred_ids", updated)
    }

    // Interactive Flashcard Quiz Mechanics
    fun startQuiz(unitId: Int) {
        _quizUnit.value = unitId
        val pool = if (unitId == 0) {
            QuestionRepository.questions
        } else {
            QuestionRepository.questions.filter { it.unit == unitId }
        }
        // Take up to 10 random questions
        val shuffled = pool.shuffled(Random(System.currentTimeMillis())).take(10)
        _quizQuestions.value = shuffled
        _quizCurrentIndex.value = 0
        _quizCorrectCount.value = 0
        _quizRevealed.value = false
        _quizFinished.value = false
        _quizActive.value = true
    }

    fun revealQuizAnswer() {
        _quizRevealed.value = true
    }

    fun answerQuizQuestion(known: Boolean) {
        val currentQue = _quizQuestions.value.getOrNull(_quizCurrentIndex.value)
        if (known && currentQue != null) {
            _quizCorrectCount.value = _quizCorrectCount.value + 1
            // Also mark as mastered dynamically to reward them!
            if (!_masteredIds.value.contains(currentQue.id)) {
                toggleMastered(currentQue.id)
            }
        }

        if (_quizCurrentIndex.value < _quizQuestions.value.size - 1) {
            _quizCurrentIndex.value = _quizCurrentIndex.value + 1
            _quizRevealed.value = false
        } else {
            _quizFinished.value = true
        }
    }

    fun restartQuiz() {
        startQuiz(_quizUnit.value)
    }

    fun endQuiz() {
        _quizActive.value = false
        _quizFinished.value = false
    }

    // SharedPreferences Helpers
    private fun saveIntSet(key: String, set: Set<Int>) {
        prefs.edit().putString(key, set.joinToString(",")).apply()
    }

    private fun loadIntSet(key: String): Set<Int> {
        val data = prefs.getString(key, "") ?: ""
        if (data.isEmpty()) return emptySet()
        return data.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val context = LocalContext.current
                val viewModel: StudyViewModel = viewModel { StudyViewModel(context) }
                MainAppScreen(viewModel)
            }
        }
    }
}

@Composable
fun MainAppScreen(viewModel: StudyViewModel) {
    val currentTab by viewModel.currentTab.collectAsState()
    
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            BottomNavigationBar(
                currentTab = currentTab,
                onTabSelected = { viewModel.setTab(it) }
            )
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            Crossfade(
                targetState = currentTab,
                animationSpec = spring(),
                label = "tab_fade"
            ) { tab ->
                when (tab) {
                    StudyTab.HOME -> DashboardScreen(viewModel)
                    StudyTab.STUDY -> StudyScreen(viewModel)
                    StudyTab.QUIZ -> QuizScreen(viewModel)
                    StudyTab.INFO -> AcademicInfoScreen(viewModel)
                }
            }
        }
    }
}

// --- NAVIGATION BAR ---
@Composable
fun BottomNavigationBar(
    currentTab: StudyTab,
    onTabSelected: (StudyTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        StudyTab.values().forEach { tab ->
            val isSelected = currentTab == tab
            val icon = when (tab) {
                StudyTab.HOME -> Icons.Default.Home
                StudyTab.STUDY -> Icons.Default.Edit
                StudyTab.QUIZ -> Icons.Default.Star
                StudyTab.INFO -> Icons.Default.Info
            }
            NavigationBarItem(
                selected = isSelected,
                onClick = { onTabSelected(tab) },
                icon = { Icon(imageVector = icon, contentDescription = tab.displayName) },
                label = { 
                    Text(
                        text = tab.displayName,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    ) 
                },
                alwaysShowLabel = true
            )
        }
    }
}

// --- DASHBOARD (HOME) SCREEN ---
@Composable
fun DashboardScreen(viewModel: StudyViewModel) {
    val query by viewModel.searchQuery.collectAsState()
    val masteredIds by viewModel.masteredIds.collectAsState()
    val starredIds by viewModel.starredIds.collectAsState()
    
    val totalQuestions = QuestionRepository.questions.size
    val totalMastered = masteredIds.size
    val totalStarred = starredIds.size
    val masteryProgress = if (totalQuestions > 0) totalMastered.toFloat() / totalQuestions else 0f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 0.dp, top = 0.dp, end = 0.dp, bottom = 16.dp)
    ) {
        // Aesthetic Image Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            ) {
                Image(
                    painter = painterResource(id = getDrawableId(LocalContext.current, "img_kurinji_banner")),
                    contentDescription = "குறிஞ்சித் மலர் உவமை",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Dark overlay gradient to ensure text readability
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "குறிஞ்சித் தமிழ் வழிகாட்டி",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "இளநிலை முதலாம் ஆண்டு - முதலாம் பருவம் (Syllabus 2026)",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Live Search Bar Component
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = { Text("வினாக்கள், ஆசிரியர்களைத் தேடுக...", fontSize = 14.sp) },
                    leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = "தேடுக") },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "அழி")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    shape = RoundedCornerShape(8.dp),
                    singleLine = true
                )
            }
        }

        // If user is searching, display matching questions directly on Home!
        if (query.trim().isNotEmpty()) {
            val filtered = QuestionRepository.questions.filter {
                it.questionText.contains(query, ignoreCase = true) ||
                        it.correctAnswer.contains(query, ignoreCase = true) ||
                        it.unitName.contains(query, ignoreCase = true)
            }
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "“${query}” தொடர்பான வினாக்கள் எதுவும் இல்லை.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "வேறு வார்த்தைகளைப் பயன்படுத்தித் தேடிப் பார்க்கவும்.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                item {
                    Text(
                        text = "தேடல் முடிவுகள் (${filtered.size})",
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp
                    )
                }
                items(filtered, key = { "search_${it.id}" }) { question ->
                    QuestionCardItem(
                        question = question,
                        viewModel = viewModel,
                        isRevealed = true, // Force reveal direct search results for convenience!
                        isMastered = masteredIds.contains(question.id),
                        isStarred = starredIds.contains(question.id),
                        onToggleReveal = { viewModel.toggleAnswer(question.id) },
                        onToggleMastered = { viewModel.toggleMastered(question.id) },
                        onToggleStarred = { viewModel.toggleStarred(question.id) }
                    )
                }
            }
        } else {
            // Standard Dashboard Contents
            item {
                Text(
                    text = "உங்களது கற்றல் நிலவரம் (Progress)",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Progress Metrics Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "மொத்தப் வினாக்கள்: $totalQuestions",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "பயிற்சி பெற்றவை: $totalMastered / $totalQuestions",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            // Percent indicator
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${(masteryProgress * 100).toInt()}%",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        // Progress gauge
                        LinearProgressIndicator(
                            progress = { masteryProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                        )
                    }
                }
            }

            // Segmented Unit Navigation
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "பாடப்பகுதி வாரியாகக் கற்க (Units)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 5 Components Grid
            item {
                val components = listOf(
                    Triple(1, "மரபுக்கவிதை", Icons.Default.Star),
                    Triple(2, "புதுக்கவிதை", Icons.Default.Edit),
                    Triple(3, "சிறுகதைகள்", Icons.Default.Face),
                    Triple(4, "உரைநடை", Icons.Default.List),
                    Triple(5, "இலக்கணம் & பொது", Icons.Default.Settings)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    components.forEach { (id, name, icon) ->
                        val unitCount = QuestionRepository.questions.count { it.unit == id }
                        val unitMastered = QuestionRepository.questions.filter { it.unit == id }.count { masteredIds.contains(it.id) }
                        val progress = if (unitCount > 0) unitMastered.toFloat() / unitCount else 0f

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    viewModel.selectUnit(id)
                                    viewModel.setTab(StudyTab.STUDY)
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(10.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = name,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Box(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "கூறு - $id : $name",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "வினாக்கள்: $unitCount | தேர்ச்சி: $unitMastered",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier
                                            .fillMaxWidth(0.95f)
                                            .height(4.dp)
                                            .clip(CircleShape),
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowForward,
                                    contentDescription = "கற்க",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Stats details
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clickable {
                            viewModel.startQuiz(0) // Quick exam over all questions!
                            viewModel.setTab(StudyTab.QUIZ)
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "சுய மதிப்பீட்டுத் தேர்வு (Practice Quiz)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "10 வினாக்கள் கொண்ட விரைவுத் தேர்வு எழுதவும்.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "தொடங்கு",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- STUDY (கற்பவை) SCREEN ---
@Composable
fun StudyScreen(viewModel: StudyViewModel) {
    val selectedUnit by viewModel.selectedUnit.collectAsState()
    val masteredIds by viewModel.masteredIds.collectAsState()
    val starredIds by viewModel.starredIds.collectAsState()
    val revealedIds by viewModel.revealedIds.collectAsState()
    
    val currentQuestions = remember(selectedUnit) {
        if (selectedUnit == 0) {
            QuestionRepository.questions
        } else {
            QuestionRepository.questions.filter { it.unit == selectedUnit }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Component filtering category buttons
        ScrollableTabRow(
            selectedTabIndex = selectedUnit,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            val tabsLabel = listOf("அனைத்தும்", "கூறு 1", "கூறு 2", "கூறு 3", "கூறு 4", "கூறு 5")
            tabsLabel.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedUnit == idx,
                    onClick = { viewModel.selectUnit(idx) },
                    text = { 
                        Text(
                            text = label, 
                            fontWeight = if (selectedUnit == idx) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp
                        ) 
                    }
                )
            }
        }

        // Action Quick Row (Reveal All / Hide All)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "மொத்த வினாக்கள்: ${currentQuestions.size}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row {
                TextButton(
                    onClick = { viewModel.revealAllAnswers(currentQuestions.map { it.id }) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("அனைத்தையும் காட்டு", fontSize = 11.sp)
                }
                TextButton(
                    onClick = { viewModel.hideAllAnswers() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("அனைத்தையும் மறை", fontSize = 11.sp)
                }
            }
        }

        // Core Questions lists
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(currentQuestions, key = { it.id }) { question ->
                QuestionCardItem(
                    question = question,
                    viewModel = viewModel,
                    isRevealed = revealedIds.contains(question.id),
                    isMastered = masteredIds.contains(question.id),
                    isStarred = starredIds.contains(question.id),
                    onToggleReveal = { viewModel.toggleAnswer(question.id) },
                    onToggleMastered = { viewModel.toggleMastered(question.id) },
                    onToggleStarred = { viewModel.toggleStarred(question.id) }
                )
            }
        }
    }
}

// --- ITEM: QUESTION CARD ---
@Composable
fun QuestionCardItem(
    question: Question,
    viewModel: StudyViewModel,
    isRevealed: Boolean,
    isMastered: Boolean,
    isStarred: Boolean,
    onToggleReveal: () -> Unit,
    onToggleMastered: () -> Unit,
    onToggleStarred: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isMastered) 1.5.dp else 0.5.dp,
                color = if (isMastered) Color(0xFF4CAF50).copy(0.7f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMastered) {
                Color(0xFFE8F5E9).copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Component identity and Star button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "வி.எண்: ${question.id}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "கூறு ${question.unit}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    // Star bookmark
                    IconButton(
                        onClick = onToggleStarred,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "முக்கியம்",
                            tint = if (isStarred) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    // Complete Check button
                    IconButton(
                        onClick = onToggleMastered,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "பயிற்சி",
                            tint = if (isMastered) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Question Text
            Text(
                text = question.questionText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Expandable correct answer panel
            AnimatedVisibility(
                visible = isRevealed,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "விடை:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = question.correctAnswer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Reveal button Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onToggleReveal,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRevealed) MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.primary,
                        contentColor = if (isRevealed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (isRevealed) "விடையை மறை" else "விடையைக் காட்டு",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// --- QUIZ SCREEN (Interactive Training Tool) ---
@Composable
fun QuizScreen(viewModel: StudyViewModel) {
    val quizActive by viewModel.quizActive.collectAsState()
    val quizFinished by viewModel.quizFinished.collectAsState()
    val quizQuestions by viewModel.quizQuestions.collectAsState()
    val currentIndex by viewModel.quizCurrentIndex.collectAsState()
    val correctCount by viewModel.quizCorrectCount.collectAsState()
    val isRevealed by viewModel.quizRevealed.collectAsState()
    val quizUnit by viewModel.quizUnit.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!quizActive) {
            // Setup / Dashboard Mode
            Text(
                text = "சுய மதிப்பீட்டுத் தேர்வு (Flashcards)",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "பாடப்பகுதியைத் தேர்ந்தெடுத்து சுயமாக விடை கூறி மதிப்பீடு செய்து பழகுங்கள்.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Component selection Grid for exams
            val units = listOf(
                Pair(0, "அனைத்துப் பகுதிகள் (100 வினாக்கள்)"),
                Pair(1, "கூறு 1 - மரபுக்கவிதை"),
                Pair(2, "கூறு 2 - புதுக்கவிதை"),
                Pair(3, "கூறு 3 - சிறுகதைகள்"),
                Pair(4, "கூறு 4 - உரைநடை / கட்டுரை"),
                Pair(5, "கூறு 5 - இலக்கணம் / பொது")
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(units) { (id, title) ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.startQuiz(id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "தொடங்கு",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        } else if (quizFinished) {
            // Quiz completed view
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val total = quizQuestions.size
                val scorePercent = if (total > 0) (correctCount.toFloat() / total) * 100 else 0f

                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .background(
                            if (scorePercent >= 70f) Color(0xFFE8F5E9) else Color(0xFFFFF3E0),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (scorePercent >= 70f) Icons.Default.Star else Icons.Default.Info,
                        contentDescription = "முடிவு",
                        tint = if (scorePercent >= 70f) Color(0xFFFFB300) else Color(0xFFFF9800),
                        modifier = Modifier.size(52.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "தேர்வு நிறைவுற்றது!",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "உங்களது மதிப்பெண்",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$correctCount / $total",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )

                // Motivating textual feedback
                Text(
                    text = when {
                        scorePercent >= 90f -> "அற்புதம்! அனைத்து வினாக்களுக்கும் சிறந்த பயிற்சி பெற்றுள்ளீர்கள்!"
                        scorePercent >= 70f -> "நன்று! தங்களது தயாரிப்பை இன்னும் சிறப்பாகத் தொடர வாழ்த்துகள்!"
                        else -> "தயக்கம் வேண்டாம், மீண்டும் ஒருமுறை பயிற்சி எடுத்துப் பாருங்கள்!"
                    },
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = { viewModel.restartQuiz() },
                    modifier = Modifier.fillMaxWidth(0.8f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("மீண்டும் எழுதத் தொடங்கு", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { viewModel.endQuiz() },
                    modifier = Modifier.fillMaxWidth(0.8f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("தேர்வை முடி", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Live active flashcard progress
            val total = quizQuestions.size
            val currentQuestion = quizQuestions.getOrNull(currentIndex)

            if (currentQuestion != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.endQuiz() }) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "வெளியேறு")
                    }
                    Text(
                        text = "தேர்ச்சி: $correctCount வினாக்கள்",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Progress Indicator
                LinearProgressIndicator(
                    progress = { (currentIndex + 1).toFloat() / total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "வினா ${currentIndex + 1} / $total",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                // The Flashcard Board
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRevealed) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "பாடப்பிரிவு: ${currentQuestion.unitName}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            text = currentQuestion.questionText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )

                        Spacer(modifier = Modifier.height(26.dp))

                        // Flip Reveal UI State content
                        AnimatedVisibility(
                            visible = isRevealed,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "சரியான விடை",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = currentQuestion.correctAnswer,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        if (!isRevealed) {
                            Spacer(modifier = Modifier.height(18.dp))
                            Button(
                                onClick = { viewModel.revealQuizAnswer() },
                                modifier = Modifier.fillMaxWidth(0.9f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("விடையைக் காட்டு (Reveal Answer)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Answer verification selection bar: user flags if they recalled correctly!
                if (isRevealed) {
                    Text(
                        text = "உங்களால் சரியாக விடை கூற முடிந்ததா?",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // "Need Review" option
                        Button(
                            onClick = { viewModel.answerQuizQuestion(false) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF5350)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "தெரியாது", tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("மறந்துவிட்டது", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        // "I knew it" option
                        Button(
                            onClick = { viewModel.answerQuizQuestion(true) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF66BB6A)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Check, contentDescription = "தெரியும்", tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("தெரியும்", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- ACADEMIC INFO SCREENS ---
@Composable
fun AcademicInfoScreen(viewModel: StudyViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "பாடப்பகுதி பற்றிய உன்னதத் தகவல்கள்",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "சிவகாசி அய்ய நாடார் ஜானகி அம்மாள் கல்லூரி (தன்னாட்சி)",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "தேர்வின் அமைப்புமுறை (Exam Pattern)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "முதலாமாண்டு இளநிலை தமிழ் மாணவர்களின் பருவத் தேர்வின் ஒரு மதிப்பெண் பகுதிக்கான முழு தயாரிப்பு கைநிலையே இச்செயலி.",
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Divider()
                Spacer(modifier = Modifier.height(8.dp))
                AcademicBadgeItem("கூறு - 1: மரபுக்கவிதை", "பாரதியார், பாரதிதாசன், கவிமணி, சுரதா, பட்டுக்கோட்டையார் முதலானோரின் பாடல்களில் உள்ள ஆழமான உண்மைகளைக் கற்கலாம்.")
                AcademicBadgeItem("கூறு - 2: புதுக்கவிதை", "அப்துல் ரகுமான், ஈரோடு தமிழன்பன், மு.மேத்தா மற்றும் அறிவுமதி முதலிய நவீன கவிஞர்களின் படைப்புகள்.")
                AcademicBadgeItem("கூறு - 3: சிறுகதைகள்", "புதுமைப்பித்தன், கு.ப.இரா, ஜெயகாந்தன், கி.ரா முதலியாரின் விசித்திரமான கதைகளின் சுருக்கங்கள்.")
                AcademicBadgeItem("கூறு - 4: உரைநடை / கட்டுரை", "தொ.பரமசிவனின் 'அறியப்படாத தமிழகம்' வழியே தமிழினத்தின் பண்பாடு, நீர் மேலாண்மை மற்றும் சமூக உணர்வுகள்.")
                AcademicBadgeItem("கூறு - 5: இலக்கணம் / பொது", "அளபெடை, குற்றியலுகரம், குற்றியலிகரம் மற்றும் வகைகளுடன் கூடிய தமிழ் மொழிக் கட்டமைப்பு.")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Study tips section
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "கற்றல் ஆலோசனைகள் (Study Tips)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1. தினம் ஒரு கூறுப் பகுதியை முழுமையாக 'பயிற்சி' (Study) திரையில் வாசித்து விடையை உறுதி செய்யுங்கள்.\n" +
                            "2. சுய மதிப்பீட்டுத் தேர்வை (Quiz) மீண்டும் மீண்டும் எழுதி உங்களது தேர்ச்சியை 90% மேல் உயர்த்துங்கள்.\n" +
                            "3. உங்களால் விடை கூற முடியாத கடின வினாக்களை நட்சத்திரக் (Star) குறியீடு செய்து வைத்து தனியாக மீள்பார்வை செய்திடுங்கள்.",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(0.9f)
                )
            }
        }
    }
}

@Composable
fun AcademicBadgeItem(title: String, desc: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            text = desc,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Helper to look up drawables dynamically in safety contexts
private fun getDrawableId(context: Context, name: String): Int {
    return context.resources.getIdentifier(name, "drawable", context.packageName)
}
