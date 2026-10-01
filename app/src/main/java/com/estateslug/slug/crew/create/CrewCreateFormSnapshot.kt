package com.estateslug.slug.crew.create

import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRegion
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime

/**
 * 크루 만들기 폼을 SavedStateHandle에 넣을 수 있는 모양(JSON 문자열)으로 바꾼다.
 * 문서·사진 선택기를 연 사이 메모리 부족으로 프로세스가 죽어도, 돌아왔을 때 긴 소개·설명 입력이 남아 있게 한다.
 * 날짜는 에포크 일, 시각은 하루 중 초, 항목은 enum 이름으로 둔다. 모르는 칸(예전 모집 시작일 등)은 버리고 읽는다.
 */
@Serializable
internal data class CrewCreateFormSnapshot(
    val title: String = "",
    val introduction: String = "",
    val regionMain: String? = null,
    val regionSub: String? = null,
    val regionDistrict: String? = null,
    /** 대상 매물(방문 순서). 고르기 화면에 다시 받지 않고 이름을 보이려고 이름·주소까지 둔다 */
    val properties: List<SavedProperty> = emptyList(),
    val placeRoad: String? = null,
    val placeJibun: String? = null,
    val placeLatitude: Double? = null,
    val placeLongitude: Double? = null,
    val placeDetail: String = "",
    val placeText: String = "",
    val meetingEpochDay: Long? = null,
    val meetingSecondOfDay: Int? = null,
    val meetingEndSecondOfDay: Int? = null,
    val recruitEndEpochDay: Long? = null,
    val capacity: String = "",
    val fee: String = "",
    val operationNotice: String = "",
    val analysisItems: List<String> = emptyList(),
    val analysisNotes: Map<String, String> = emptyMap(),
) {
    @Serializable
    data class SavedProperty(val id: String, val name: String, val address: String)

    fun toForm(): CrewCreateForm = CrewCreateForm(
        title = title,
        introduction = introduction,
        region = regionMain?.let { CrewRegion(it, regionSub.orEmpty(), regionDistrict.orEmpty()) },
        properties = properties.map { CrewProperty(it.id, it.name, it.address) },
        place = if (placeRoad != null && placeLatitude != null && placeLongitude != null) {
            AddressResult(placeRoad, placeJibun.orEmpty(), placeLatitude, placeLongitude)
        } else {
            null
        },
        placeDetail = placeDetail,
        placeText = placeText,
        meetingDate = meetingEpochDay?.let(LocalDate::ofEpochDay),
        meetingTime = meetingSecondOfDay?.let { LocalTime.ofSecondOfDay(it.toLong()) },
        meetingEndTime = meetingEndSecondOfDay?.let { LocalTime.ofSecondOfDay(it.toLong()) },
        recruitEnd = recruitEndEpochDay?.let(LocalDate::ofEpochDay),
        capacity = capacity,
        fee = fee,
        operationNotice = operationNotice,
        analysisItems = analysisItems.mapNotNull(::analysisItemOf),
        analysisNotes = analysisNotes.mapNotNull { (key, note) -> analysisItemOf(key)?.let { it to note } }.toMap(),
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(form: CrewCreateForm): String = json.encodeToString(serializer(), from(form))

        fun decode(text: String): CrewCreateForm = json.decodeFromString(serializer(), text).toForm()

        private fun from(form: CrewCreateForm) = CrewCreateFormSnapshot(
            title = form.title,
            introduction = form.introduction,
            regionMain = form.region?.main,
            regionSub = form.region?.sub,
            regionDistrict = form.region?.district,
            properties = form.properties.map { SavedProperty(it.id, it.name, it.address) },
            placeRoad = form.place?.roadAddress,
            placeJibun = form.place?.jibunAddress,
            placeLatitude = form.place?.latitude,
            placeLongitude = form.place?.longitude,
            placeDetail = form.placeDetail,
            placeText = form.placeText,
            meetingEpochDay = form.meetingDate?.toEpochDay(),
            meetingSecondOfDay = form.meetingTime?.toSecondOfDay(),
            meetingEndSecondOfDay = form.meetingEndTime?.toSecondOfDay(),
            recruitEndEpochDay = form.recruitEnd?.toEpochDay(),
            capacity = form.capacity,
            fee = form.fee,
            operationNotice = form.operationNotice,
            analysisItems = form.analysisItems.map { it.name },
            analysisNotes = form.analysisNotes.mapKeys { it.key.name },
        )

        private fun analysisItemOf(name: String) = CrewAnalysisItem.entries.find { it.name == name }
    }
}
