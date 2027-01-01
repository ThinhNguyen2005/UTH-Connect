package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.MyRideActivity
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class GetMyRideActivityUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(): Result<MyRideActivity> = coroutineScope {
        val postsDeferred = async { repository.myPosts() }
        val matchesDeferred = async { repository.myMatches() }
        val posts = postsDeferred.await().getOrElse { return@coroutineScope Result.failure(it) }
        val matches = matchesDeferred.await().getOrElse { return@coroutineScope Result.failure(it) }
        Result.success(MyRideActivity(posts = posts, matches = matches))
    }
}
