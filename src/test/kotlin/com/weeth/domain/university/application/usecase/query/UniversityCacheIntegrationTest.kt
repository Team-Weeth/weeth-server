package com.weeth.domain.university.application.usecase.query

import com.ninjasquad.springmockk.MockkBean
import com.weeth.domain.university.application.mapper.UniversityMapper
import com.weeth.domain.university.domain.model.MajorData
import com.weeth.domain.university.domain.model.SchoolData
import com.weeth.domain.university.domain.port.UniversityInfoPort
import com.weeth.global.config.CacheConfig
import com.weeth.global.config.properties.UniversityManualMajorConfig
import com.weeth.global.config.properties.UniversityProperties
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration
import org.springframework.cache.CacheManager
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.data.redis.cache.RedisCacheManager
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.containers.GenericContainer
import org.testcontainers.utility.DockerImageName
import javax.sql.DataSource

/*
    [캐시 통합 테스트]
    - 실제 Redis(Testcontainers)와 Spring Cache AOP를 사용하여 캐시 동작을 검증합니다.
    - UniversityInfoPort는 Mock으로 대체하여 실제 CareerNet API를 호출하지 않습니다.
    - 각 테스트 전 캐시를 초기화하여 테스트 간 간섭을 방지합니다.
    - 성능 벤치마크는 UniversityRealApiCacheTest에서 실제 API를 사용해 측정합니다.
 */
@SpringBootTest(
    classes = [CacheConfig::class, UniversityCacheTestConfiguration::class],
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties =
        [
            "university.manual-majors-json=" +
                "[{\"name\":\"인공지능학과\",\"category\":\"공학계열\"}]",
        ],
)
@ActiveProfiles("test")
class UniversityCacheIntegrationTest(
    private val getUniversityQueryService: GetUniversityQueryService,
    @MockkBean private val universityInfoPort: UniversityInfoPort,
    private val cacheManager: CacheManager,
    private val context: ApplicationContext,
) : DescribeSpec({

        val schoolData = (1..20).map { SchoolData("학교$it", "서울") }
        val majorData = (1..20).map { MajorData("학과$it", "공학계열") }

        beforeEach {
            clearMocks(universityInfoPort)
            cacheManager.getCache("schools")?.clear()
            cacheManager.getCache("majors")?.clear()
        }

        describe("테스트 리소스 범위") {
            it("실제 Redis 캐시를 검증하며 JPA DataSource는 생성하지 않는다") {
                cacheManager.shouldBeInstanceOf<RedisCacheManager>()
                context.getBeansOfType(DataSource::class.java).isEmpty() shouldBe true
            }
        }

        describe("getSchools") {
            context("캐시 미스") {
                it("UniversityInfoPort를 1번 호출하고 결과를 반환한다") {
                    every { universityInfoPort.getSchools() } returns schoolData

                    val result = getUniversityQueryService.getSchools()

                    result shouldHaveSize 20
                    verify(exactly = 1) { universityInfoPort.getSchools() }
                }
            }

            context("캐시 히트") {
                it("두 번 호출해도 포트는 1번만 호출된다") {
                    every { universityInfoPort.getSchools() } returns schoolData

                    getUniversityQueryService.getSchools() // cache miss
                    getUniversityQueryService.getSchools() // cache hit

                    verify(exactly = 1) { universityInfoPort.getSchools() }
                }

                it("캐시에서 반환한 결과가 포트 응답과 동일하다") {
                    every { universityInfoPort.getSchools() } returns schoolData

                    val first = getUniversityQueryService.getSchools()
                    val second = getUniversityQueryService.getSchools()

                    first shouldBe second
                }
            }
        }

        describe("getMajors") {
            context("캐시 미스") {
                it("UniversityInfoPort를 1번 호출하고 결과를 반환한다") {
                    every { universityInfoPort.getMajors() } returns majorData

                    val result = getUniversityQueryService.getMajors()

                    result shouldHaveSize 21
                    verify(exactly = 1) { universityInfoPort.getMajors() }
                }
            }

            context("캐시 히트") {
                it("두 번 호출해도 포트는 1번만 호출된다") {
                    every { universityInfoPort.getMajors() } returns majorData

                    getUniversityQueryService.getMajors() // cache miss
                    getUniversityQueryService.getMajors() // cache hit

                    verify(exactly = 1) { universityInfoPort.getMajors() }
                }

                it("캐시에서 반환한 결과가 포트 응답과 동일하다") {
                    every { universityInfoPort.getMajors() } returns majorData

                    val first = getUniversityQueryService.getMajors()
                    val second = getUniversityQueryService.getMajors()

                    first shouldBe second
                }
            }
        }
    })

@TestConfiguration(proxyBeanMethods = false)
@EnableConfigurationProperties(UniversityProperties::class)
@Import(GetUniversityQueryService::class, UniversityMapper::class, UniversityManualMajorConfig::class)
@ImportAutoConfiguration(
    JacksonAutoConfiguration::class,
    RedisAutoConfiguration::class,
    ServiceConnectionAutoConfiguration::class,
)
private class UniversityCacheTestConfiguration {
    @Bean
    @ServiceConnection(name = "redis")
    fun redisContainer(): GenericContainer<*> =
        GenericContainer(DockerImageName.parse("redis:7.2.7")).withExposedPorts(6379)
}
