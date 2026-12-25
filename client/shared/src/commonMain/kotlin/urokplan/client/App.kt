package urokplan.client

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavBackStackEntry
import androidx.savedstate.read
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import urokplan.client.assignments.AssignmentListScreen
import urokplan.client.assignments.AssignmentModel
import urokplan.client.assignments.AssignmentRepository
import urokplan.client.assignments.AssignmentScreen
import urokplan.client.assignments.CreateAssignmentScreen
import urokplan.client.assignments.DraftModel
import urokplan.client.auth.Account
import urokplan.client.auth.AuthScreen
import urokplan.client.auth.SessionModel
import urokplan.client.connections.ConnectionModel
import urokplan.client.connections.ConnectionRepository
import urokplan.client.connections.ConnectionScreen
import urokplan.client.courses.CourseDetailScreen
import urokplan.client.courses.CourseListScreen
import urokplan.client.courses.CourseModel
import urokplan.client.courses.CourseRepository
import urokplan.client.courses.CreateCourseScreen
import urokplan.client.network.Api
import urokplan.client.payments.PaymentModel
import urokplan.client.payments.PaymentRepository
import urokplan.client.payments.PaymentScreen
import urokplan.client.profile.ProfileScreen
import urokplan.client.schedule.CreateLessonScreen
import urokplan.client.schedule.LessonScreen
import urokplan.client.schedule.ScheduleModel
import urokplan.client.schedule.ScheduleRepository
import urokplan.client.schedule.ScheduleScreen
import urokplan.client.theme.UrokPlanTheme
import org.jetbrains.compose.resources.stringResource
import urokplan.client.resources.Res
import urokplan.client.resources.schedule
import urokplan.client.resources.courses
import urokplan.client.resources.assignments
import urokplan.client.resources.profile

@Composable
fun App(settings: Settings) {
    val session = viewModel { SessionModel(Api(), settings) }
    val account by session.account.collectAsState()
    val revision by session.sessionRevision.collectAsState()
    UrokPlanTheme {
        key(revision) {
            val current = account
            if (current == null) AuthScreen(session)
            else Workspace(session, settings, current)
        }
    }
}

@Composable
private fun Workspace(session: SessionModel, settings: Settings, account: Account) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val tabs = listOf("schedule" to stringResource(Res.string.schedule), "courses" to stringResource(Res.string.courses), "assignments" to stringResource(Res.string.assignments), "profile" to stringResource(Res.string.profile))
    val route = entry?.destination?.route ?: "schedule"
    val root = tabs.any { it.first == route }
    val api = session.api
    val courses = remember { CourseRepository(api) }
    val relationships = remember { ConnectionRepository(api) }
    val schedule = remember { ScheduleRepository(api) }
    val assignments = remember { AssignmentRepository(api) }
    val payments = remember { PaymentRepository(api) }
    val select: (String) -> Unit = { target ->
        nav.navigate(target) {
            popUpTo(nav.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        Scaffold(bottomBar = {
            if (!wide && root) NavigationBar {
                tabs.forEach { (target, label) -> NavigationBarItem(route == target, { select(target) }, icon = { Text(label.take(1)) }, label = { Text(label) }) }
            }
        }) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (wide && root) NavigationRail {
                    tabs.forEach { (target, label) -> NavigationRailItem(route == target, { select(target) }, icon = { Text(label.take(1)) }, label = { Text(label) }) }
                }
                NavHost(nav, "schedule", Modifier.weight(1f)) {
                    composable("schedule") {
                        val model = viewModel { ScheduleModel(schedule, courses, assignments) }
                        ScheduleScreen(model, account, { nav.navigate("lesson/$it") }, { nav.navigate("lesson-create") })
                    }
                    composable("courses") {
                        val model = viewModel { CourseModel(courses, relationships) }
                        CourseListScreen(model, account, { nav.navigate("course/$it") }, { nav.navigate("course-create") })
                    }
                    composable("course-create") {
                        val model = viewModel { CourseModel(courses, relationships) }
                        CreateCourseScreen(model, { nav.popBackStack() }) { nav.replaceForm("course-create", "course/$it") }
                    }
                    composable("course/{id}") { page ->
                        val id = page.argument("id")
                        val model = viewModel { CourseModel(courses, relationships) }
                        CourseDetailScreen(model, id, account, { nav.popBackStack() }) { nav.navigate("payment/$id/$it") }
                    }
                    composable("lesson-create") {
                        val model = viewModel { ScheduleModel(schedule, courses, assignments) }
                        CreateLessonScreen(model, { nav.popBackStack() }) { nav.replaceForm("lesson-create", "lesson/$it") }
                    }
                    composable("lesson/{id}") { page ->
                        val id = page.argument("id")
                        val model = viewModel { ScheduleModel(schedule, courses, assignments) }
                        LessonScreen(model, id, account, { nav.popBackStack() }, { nav.navigate("assignment/new/$id") }, { nav.openRelated("assignment/$it") }) { course, student -> nav.navigate("payment/$course/$student") }
                    }
                    composable("assignments") {
                        val model = viewModel { AssignmentModel(assignments, schedule) }
                        AssignmentListScreen(model) { nav.navigate("assignment/$it") }
                    }
                    composable("assignment/new/{lesson}") { page ->
                        val lesson = page.argument("lesson")
                        val model = viewModel { AssignmentModel(assignments, schedule) }
                        CreateAssignmentScreen(model, lesson, { nav.popBackStack() }) { nav.replaceForm("assignment/new/{lesson}", "assignment/$it") }
                    }
                    composable("assignment/{id}") { page ->
                        val id = page.argument("id")
                        val model = viewModel { AssignmentModel(assignments, schedule) }
                        val draft = viewModel { DraftModel(assignments, id, account.publicId) }
                        AssignmentScreen(model, draft, id, account, { nav.openRelated("lesson/$it") }) { nav.popBackStack() }
                    }
                    composable("payment/{course}/{student}") { page ->
                        val course = page.argument("course")
                        val student = page.argument("student")
                        val model = viewModel { PaymentModel(payments, settings, api.server, account.publicId, course, student) }
                        PaymentScreen(model, account.publicId == student) { nav.popBackStack() }
                    }
                    composable("profile") { ProfileScreen(session, account) { nav.navigate("connections") } }
                    composable("connections") {
                        val model = viewModel { ConnectionModel(relationships, account) }
                        ConnectionScreen(model) { nav.popBackStack() }
                    }
                }
            }
        }
    }
}

private fun NavHostController.replaceForm(form: String{ mutableStateOf(false) }, destination: String) {
    navigate(destination) { popUpTo(form) { inclusive = true } }
}

private fun NavBackStackEntry.argument(name: String): String = requireNotNull(arguments).read { getString(name) }

private fun NavHostController.openRelated(destination: String) {
    if (!popBackStack(destination, inclusive = false)) navigate(destination) { launchSingleTop = true }
}
