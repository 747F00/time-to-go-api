package org.f00.timetogo.navigator

import org.f00.timetogo.exception.CustomException
import org.f00.timetogo.place.Place
import org.f00.timetogo.place.PlaceService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class NavigatorService
    @Autowired
    constructor(
        private val odsayService: OdsayService,
        private val placeService: PlaceService,
    ) {
        /**
         * ODsay returns a static total trip time (not a schedule-aware arrival), so the
         * latest departure is simply `arrivalTime - totalTime`. One ODsay call yields both the
         * departure time and the route breakdown.
         */
        fun getDeparturePath(
            startPlace: Place,
            endPlace: Place,
            targetArrivalTime: LocalDateTime,
            transportation: Transportation,
        ): Path {
            if (transportation != Transportation.PUBTRANS) {
                throw CustomException("현재는 대중교통 길찾기만 지원해요.")
            }

            val start = ensureCoords(startPlace)
            val end = ensureCoords(endPlace)

            val result = odsayService.search(start, end)
            if (result.routes.isEmpty()) {
                throw CustomException("대중교통 경로를 찾을 수 없어요.")
            }

            val departureTime = targetArrivalTime.minusSeconds(result.totalTimeSeconds.toLong())
            return Path(departureTime, result.totalTimeSeconds, result.routes)
        }

        /** Resolve coordinates via Kakao only when the client didn't already provide them. */
        private fun ensureCoords(place: Place): Place =
            if (place.longitude != null && place.latitude != null) {
                place
            } else {
                placeService.getPlace(place.name, null, null)
            }
    }
