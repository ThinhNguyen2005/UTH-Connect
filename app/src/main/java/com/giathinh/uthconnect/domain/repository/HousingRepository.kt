package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.HousingListing

interface HousingRepository {
    suspend fun getListings(): Result<List<HousingListing>>

    /** Tải phân trang kèm tìm kiếm phía server (`limit`/`offset`/`searchQuery`). */
    suspend fun getListingsPage(
        limit: Int,
        offset: Int,
        searchQuery: String? = null,
    ): Result<List<HousingListing>> = getListings().map { all ->
        val q = searchQuery?.trim().orEmpty()
        val matched = if (q.isEmpty()) {
            all
        } else {
            all.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.addressLabel.contains(q, ignoreCase = true)
            }
        }
        matched.drop(offset).take(limit)
    }

    /** Explicit refresh bypasses cached feed data while preserving the requested page/filter. */
    suspend fun refreshListingsPage(
        limit: Int,
        offset: Int,
        searchQuery: String? = null,
    ): Result<List<HousingListing>> = getListingsPage(limit, offset, searchQuery)

    /** Tin của chính người đăng — mọi trạng thái, kể cả PENDING/REJECTED (màn "Tin của tôi"). */
    suspend fun getMyListings(): Result<List<HousingListing>>

    suspend fun getListingById(id: String): Result<HousingListing>

    suspend fun createListing(listing: HousingListing): Result<HousingListing>

    suspend fun updateListing(listing: HousingListing): Result<HousingListing>

    suspend fun markListingFulfilled(id: String): Result<Unit>

    suspend fun deleteListing(id: String): Result<Unit>

    /**
     * Báo tin ảo/sai sự thật. Backend quyết định ẩn tin khi đủ ngưỡng
     * (README 3.2: 3 báo cáo) — client không tự đổi `status` được.
     */
    suspend fun reportListing(listingId: String, reason: String): Result<Unit>
}
