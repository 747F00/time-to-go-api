package org.f00.timetogo.navigator

/**
 * ODsay does not return display colors for transit lines (Naver previously did). We map the
 * ODsay subway line code / bus type code to a best-effort hex color so the [Vehicle] response
 * keeps the `color`/`darkColor` shape the frontend expects. Unknown codes fall back to gray.
 */
object TransitColors {
    private const val DEFAULT = "#A0A0A0"

    // Seoul metropolitan subway line colors, keyed by ODsay subwayCode.
    private val SUBWAY =
        mapOf(
            1 to "#0052A4",
            2 to "#00A84D",
            3 to "#EF7C1C",
            4 to "#00A5DE",
            5 to "#996CAC",
            6 to "#CD7C2F",
            7 to "#747F00",
            8 to "#E6186C",
            9 to "#BDB092",
        )

    // Seoul bus type colors, keyed by ODsay bus `type`:
    // 1 일반, 2 좌석, 3 마을, 4 직행좌석, 5 공항, 6 간선급행,
    // 11 간선(파랑), 12 지선(초록), 13 순환, 14 광역(빨강).
    private val BUS =
        mapOf(
            1 to "#33CC99",
            2 to "#33CC99",
            3 to "#5BB025",
            4 to "#E60012",
            5 to "#AA9872",
            6 to "#E60012",
            11 to "#0068B7",
            12 to "#53B332",
            13 to "#F99D1C",
            14 to "#E60012",
        )

    fun forSubway(code: Int?): String = SUBWAY[code] ?: DEFAULT

    fun forBus(type: Int?): String = BUS[type] ?: "#3D5BAB"
}
