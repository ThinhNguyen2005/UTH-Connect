package com.giathinh.uthconnect.presentation.studentassistant

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import com.giathinh.uthconnect.presentation.books.navigation.BookDetailDestination
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.housing.HousingDetailDestination
import com.giathinh.uthconnect.presentation.lostfound.LostFoundDestination
import com.giathinh.uthconnect.presentation.lostfound.LostFoundDetailDestination
import kotlinx.serialization.Serializable

@Serializable
data object StudentAssistantDestination

fun NavGraphBuilder.studentAssistantScreen(
    navController: NavHostController,
    enabled: Boolean,
) {
    composable<StudentAssistantDestination> {
        if (!enabled) {
            androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
        } else {
            StudentAssistantRoute(
                onBack = { navController.popBackStack() },
                onOpenItem = { topic, id -> navController.navigateToStudentAssistantItem(topic, id) },
            )
        }
    }
}

internal fun NavHostController.navigateToStudentAssistantItem(topic: StudentAssistantTopic, id: String) {
    when (topic) {
        StudentAssistantTopic.HOUSING_SEARCH -> navigate(HousingDetailDestination(id))
        StudentAssistantTopic.EVENT_SEARCH -> navigate(EventDetailDestination(id))
        StudentAssistantTopic.BOOK_SEARCH -> navigate(BookDetailDestination(id))
        StudentAssistantTopic.LOST_FOUND_SEARCH -> navigate(LostFoundDetailDestination(listingId = id))
        else -> Unit
    }
}
