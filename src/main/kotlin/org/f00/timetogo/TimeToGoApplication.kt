package org.f00.timetogo

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class TimeToGoApplication

fun main(args: Array<String>) {
    runApplication<TimeToGoApplication>(*args)
}
