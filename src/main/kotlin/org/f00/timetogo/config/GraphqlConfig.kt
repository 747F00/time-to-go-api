package org.f00.timetogo.config

import graphql.schema.TypeResolver
import org.f00.timetogo.bike.BikePlace
import org.f00.timetogo.place.PlaceResolver
import org.f00.timetogo.pubtrans.PubtransPlace
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.graphql.execution.RuntimeWiringConfigurer

@Configuration
class GraphqlConfig {
    @Bean
    fun runtimeWiringConfigurer(placeResolver: PlaceResolver): RuntimeWiringConfigurer {
        return RuntimeWiringConfigurer { wiring ->
            wiring.type("Query") { builder ->
                builder.dataFetcher("places") { env ->
                    placeResolver.places(
                        env.getArgument("long"),
                        env.getArgument("lat"),
                        env.getArgument("placeName"),
                    )
                }
                builder.dataFetcher("departureTime") { env ->
                    placeResolver.departureTime(
                        env.getArgument("departure"),
                        env.getArgument("arrival"),
                        env.getArgument("arrivalTime"),
                        env.getArgument("trans"),
                    )
                }
            }.type("Place") { builder ->
                builder.typeResolver(placeTypeResolver())
            }
        }
    }

    @Bean
    fun placeTypeResolver(): TypeResolver {
        return TypeResolver { env ->
            val javaObject = env.getObject<Any>()
            when (javaObject) {
                is PubtransPlace -> env.schema.getObjectType("PubtransPlace")
                is BikePlace -> env.schema.getObjectType("BikePlace")
                else -> null
            }
        }
    }
}
