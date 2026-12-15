package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.DeliveryPhase
import com.giathinh.uthconnect.domain.model.UtilityModule
import com.giathinh.uthconnect.domain.model.UtilityModuleId
import com.giathinh.uthconnect.domain.repository.UtilityModuleRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Static catalog of utility modules aligned with `docs/Design.md` section 3.
 * Intentionally retained and bound in `data/di/UtilitiesDataModule.kt` to drive
 * feature availability in the Utilities grid without an extra backend table.
 */
@Singleton
class StaticUtilityModuleRepository @Inject constructor() : UtilityModuleRepository {

    override suspend fun modules(): Result<List<UtilityModule>> = Result.success(
        listOf(
            // `enabled` = màn thật đã tồn tại trong repo, không phải đã "đạt" trên giấy.
            // Sự kiện và Đồ thất lạc không còn là tab đáy nên lưới Tiện ích là điểm vào
            // duy nhất — để disabled ở đây nghĩa là mất đường vào tính năng đã code xong.
            UtilityModule(UtilityModuleId.EVENTS, DeliveryPhase.MVP, enabled = true),
            UtilityModule(UtilityModuleId.PUBLISH_ANNOUNCEMENT, DeliveryPhase.MVP, enabled = true),
            UtilityModule(UtilityModuleId.TIMETABLE, DeliveryPhase.PHASE_2, enabled = false),
            UtilityModule(UtilityModuleId.LOST_FOUND, DeliveryPhase.PHASE_3, enabled = true),
            UtilityModule(UtilityModuleId.BOOKS, DeliveryPhase.PHASE_3, enabled = true),
            UtilityModule(UtilityModuleId.HOUSING, DeliveryPhase.BACKLOG, enabled = true),
            UtilityModule(UtilityModuleId.INCIDENTS, DeliveryPhase.PHASE_3, enabled = true),
            UtilityModule(UtilityModuleId.RIDE_SHARE, DeliveryPhase.BACKLOG, enabled = false),
        ),
    )
}
