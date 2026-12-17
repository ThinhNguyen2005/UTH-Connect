package com.giathinh.uthconnect.presentation.studentassistant

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import com.giathinh.uthconnect.presentation.books.navigation.BookDetailDestination
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.housing.HousingDetailDestination
import kotlinx.serialization.Serializable

@Serializable
data object StudentAssistantDestination

fun NavGraphBuilder.studentAssistantScreen(
    navController: NavHostController,
    enabled: Boolean,
    aiEnabled: Boolean = true,
) {
    composable<StudentAssistantDestination> {
        if (!enabled) {
            androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
        } else {
            StudentAssistantRoute(
                onBack = { navController.popBackStack() },
                onOpenItem = { topic, id -> navController.navigateToStudentAssistantItem(topic, id) },
                aiEnabled = aiEnabled,
            )
        }
    }
}

internal fun NavHostController.navigateToStudentAssistantItem(topic: StudentAssistantTopic, id: String) {
    when (topic) {
        StudentAssistantTopic.HOUSING_SEARCH -> navigate(HousingDetailDestination(id))
        StudentAssistantTopic.EVENT_SEARCH -> navigate(EventDetailDestination(id))
        StudentAssistantTopic.BOOK_SEARCH -> navigate(BookDetailDestination(id))
        else -> Unit
    }
}
