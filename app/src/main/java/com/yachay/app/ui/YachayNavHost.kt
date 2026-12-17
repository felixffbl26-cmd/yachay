package com.yachay.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yachay.app.LaunchRequests
import com.yachay.app.container
import com.yachay.app.recording.RecordingController
import com.yachay.app.ui.components.DockDestination
import com.yachay.app.ui.components.DockNavigationState
import com.yachay.app.ui.components.FloatingNavigationDock
import com.yachay.app.ui.components.GlassToastHost
import com.yachay.app.ui.lecture.LectureNav
import com.yachay.app.ui.lecture.LectureScreen
import com.yachay.app.ui.record.RecordScreen
import com.yachay.app.ui.settings.SettingsScreen
import com.yachay.app.ui.study.ChatScreen
import com.yachay.app.ui.study.ConceptMapScreen
import com.yachay.app.ui.study.GuideScreen
import com.yachay.app.ui.study.NewGuideScreen
import com.yachay.app.ui.study.QuizScreen
import com.yachay.app.ui.study.ReviewScreen
import com.yachay.app.ui.study.SearchScreen
import com.yachay.app.ui.study.StudyNav
import com.yachay.app.ui.study.StudyScreen
import com.yachay.app.ui.subjects.HomeScreen
import com.yachay.app.ui.subjects.SubjectScreen

private object Routes {
    const val HOME = "home"
    const val STUDY = "study"
    const val RECORD = "record?subject={subject}&auto={auto}"
    const val SETTINGS = "settings"
    const val SUBJECT = "subject/{id}"
    const val LECTURE = "lecture/{id}"
    const val SEARCH = "search"
    const val REVIEW = "review?lecture={lecture}"
    const val QUIZ = "quiz/{id}"
    const val CHAT = "chat/{id}"
    const val GUIDE = "guide/{id}"
    const val NEW_GUIDE = "newguide/{id}"
    const val MAP = "map/{id}"
    const val PROFILE = "profile"

    fun record(
        subject: Long? = null,
        auto: Boolean = false,
    ) = if (subject == null) "record" else "record?subject=$subject&auto=$auto"

    fun review(lecture: Long? = null) = if (lecture == null) "review" else "review?lecture=$lecture"
}

private val idArg = listOf(navArgument("id") { type = NavType.LongType })

@Composable
fun YachayNavHost() {
    val container = LocalContext.current.container
    val profile by container.profiles.profile.collectAsState()
    // La primera vez: bienvenida y perfil; después, la app.
    if (!profile.onboarded) {
        com.yachay.app.ui.profile.WelcomeScreen()
        return
    }
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    // Sólo interesa si se está grabando: el estado cambia diez veces por segundo y redibujaría todo.
    val recording by remember { RecordingController.state.map { it.lectureId != null }.distinctUntilChanged() }.collectAsState(initial = false)
    val now = remember { System.currentTimeMillis() }
    val dueCards by container.db.flashcards().observeDueCount(now).collectAsState(initial = 0)
    val route = backStack?.destination?.route
    val toasts = remember { SnackbarHostState() }

    // Al terminar de grabar se abre la clase recién guardada.
    LaunchedEffect(Unit) {
        RecordingController.finished.collect { id ->
            nav.navigate("lecture/$id") { popUpTo(Routes.HOME) }
        }
    }
    // El aviso del horario: abrir Grabar con la materia y empezar.
    LaunchedEffect(Unit) {
        LaunchRequests.recordSubject.collect { subject ->
            if (subject != null) {
                LaunchRequests.recordSubject.value = null
                nav.goTo(Routes.record(subject, auto = true))
            }
        }
    }
    LaunchedEffect(Unit) { container.messages.collect { toasts.showSnackbar(it) } }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
        NavHost(navController = nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenSubject = { nav.navigate("subject/$it") },
                    onOpenLecture = { nav.navigate("lecture/$it") },
                    onOpenRecord = { nav.goTo(Routes.record()) },
                    onOpenSettings = { nav.goTo(Routes.SETTINGS) },
                    onOpenStudy = { nav.goTo(Routes.STUDY) },
                )
            }
            composable(Routes.STUDY) {
                StudyScreen(
                    StudyNav(
                        review = { nav.navigate(Routes.review()) },
                        lecture = { nav.navigate("lecture/$it") },
                        guide = { nav.navigate("guide/$it") },
                        chat = { nav.navigate("chat/$it") },
                        newGuide = { nav.navigate("newguide/$it") },
                    ),
                )
            }
            composable(
                Routes.RECORD,
                arguments =
                    listOf(
                        navArgument("subject") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                        navArgument("auto") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
            ) { entry ->
                val subject = entry.arguments?.getLong("subject")?.takeIf { it >= 0 }
                RecordScreen(preselectedSubject = subject, onOpenSettings = { nav.goTo(Routes.SETTINGS) }, autoStart = entry.arguments?.getBoolean("auto") == true)
            }
            composable(Routes.SETTINGS) { SettingsScreen(onOpenProfile = { nav.navigate(Routes.PROFILE) }) }
            composable(Routes.PROFILE) { com.yachay.app.ui.profile.ProfileScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.SEARCH) { SearchScreen(onBack = { nav.popBackStack() }, onOpenLecture = { nav.navigate("lecture/$it") }) }
            composable(Routes.SUBJECT, arguments = idArg) { entry ->
                SubjectScreen(
                    subjectId = entry.arguments!!.getLong("id"),
                    onBack = { nav.popBackStack() },
                    onRecord = { nav.goTo(Routes.record(it)) },
                    onOpenLecture = { nav.navigate("lecture/$it") },
                    onChat = { nav.navigate("chat/$it") },
                    onNewGuide = { nav.navigate("newguide/$it") },
                )
            }
            composable(Routes.LECTURE, arguments = idArg) { entry ->
                LectureScreen(
                    lectureId = entry.arguments!!.getLong("id"),
                    nav =
                        LectureNav(
                            back = { nav.popBackStack() },
                            settings = { nav.goTo(Routes.SETTINGS) },
                            quiz = { nav.navigate("quiz/$it") },
                            map = { nav.navigate("map/$it") },
                            review = { nav.navigate(Routes.review(it)) },
                        ),
                )
            }
            composable(Routes.REVIEW, arguments = listOf(navArgument("lecture") { type = NavType.LongType; defaultValue = -1L })) { entry ->
                ReviewScreen(lectureId = entry.arguments?.getLong("lecture")?.takeIf { it >= 0 }, onBack = { nav.popBackStack() })
            }
            composable(Routes.QUIZ, arguments = idArg) { entry -> QuizScreen(entry.arguments!!.getLong("id"), onBack = { nav.popBackStack() }) }
            composable(Routes.CHAT, arguments = idArg) { entry ->
                ChatScreen(entry.arguments!!.getLong("id"), onBack = { nav.popBackStack() }, onOpenLecture = { nav.navigate("lecture/$it") })
            }
            composable(Routes.GUIDE, arguments = idArg) { entry -> GuideScreen(entry.arguments!!.getLong("id"), onBack = { nav.popBackStack() }) }
            composable(Routes.NEW_GUIDE, arguments = idArg) { entry ->
                NewGuideScreen(entry.arguments!!.getLong("id"), onBack = { nav.popBackStack() }, onCreated = { id ->
                    nav.navigate("guide/$id") { popUpTo(Routes.NEW_GUIDE) { inclusive = true } }
                })
            }
            composable(Routes.MAP, arguments = idArg) { entry -> ConceptMapScreen(entry.arguments!!.getLong("id"), onBack = { nav.popBackStack() }) }
        }
        Box(Modifier.align(Alignment.BottomCenter)) { GlassToastHost(toasts) }
        }
        // La barra va debajo del contenido, no encima: nunca tapa el final de una pantalla.
        val dockRoute =
            when (route) {
                Routes.HOME -> DockDestination.SUBJECTS.id
                Routes.STUDY -> DockDestination.STUDY.id
                Routes.RECORD -> DockDestination.RECORD.id
                Routes.SETTINGS -> DockDestination.SETTINGS.id
                else -> null
            }
        if (dockRoute != null) {
                FloatingNavigationDock(
                    navigation =
                        DockNavigationState(
                            currentRoute = dockRoute,
                            isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE,
                            recording = recording,
                            dueCards = dueCards,
                        ),
                    onSearch = { nav.navigate(Routes.SEARCH) },
                    onNavigate = { id ->
                        when (id) {
                            DockDestination.SUBJECTS.id -> nav.goTo(Routes.HOME)
                            DockDestination.STUDY.id -> nav.goTo(Routes.STUDY)
                            DockDestination.RECORD.id -> nav.goTo(Routes.record())
                            else -> nav.goTo(Routes.SETTINGS)
                        }
                    },
                )
        }
    }
}

/** Navegación entre los destinos del dock: sin apilar copias de la misma pantalla. */
private fun NavHostController.goTo(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = false }
        launchSingleTop = true
    }
}
