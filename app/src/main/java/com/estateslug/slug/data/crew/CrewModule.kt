package com.estateslug.slug.data.crew

import com.estateslug.slug.data.crew.remote.CrewPublicService
import com.estateslug.slug.data.crew.remote.CrewUserService
import com.estateslug.slug.data.crew.remote.RemoteCrewRepository
import com.estateslug.slug.data.network.WithAccessTokenForbiddenAsError
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import com.estateslug.slug.domain.crew.CrewPolicy
import java.time.Clock
import javax.inject.Singleton

/** 크루 저장소는 서버 구현을 쓴다. 목 구현(MockCrewRepository)은 단위 테스트와 Compose 미리보기에서만 쓴다 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class CrewModule {

    @Singleton
    @Binds
    abstract fun bindCrewRepository(impl: RemoteCrewRepository): CrewRepository

    companion object {
        /**
         * 크루 기능의 "오늘". 저장소와 화면이 같은 시계를 써서 D-day·기한 판정이 어긋나지 않게 한다(테스트는 고정 시계).
         * 서버의 마감 검증이 한국 시각이라 기기 시간대와 관계없이 서울 시각으로 센다.
         */
        @Provides
        fun provideClock(): Clock = Clock.system(CrewPolicy.ZONE)

        /**
         * 공개 조회도 게이트웨이가 토큰을 요구해 토큰을 붙인다. 403은 "권한 없음" 업무 오류라 세션 만료로 보지 않는
         * 클라이언트를 쓴다(기본 클라이언트는 403에 로그아웃한다).
         */
        @Provides
        @Singleton
        fun provideCrewPublicService(@WithAccessTokenForbiddenAsError retrofit: Retrofit): CrewPublicService =
            retrofit.create(CrewPublicService::class.java)

        @Provides
        @Singleton
        fun provideCrewUserService(@WithAccessTokenForbiddenAsError retrofit: Retrofit): CrewUserService =
            retrofit.create(CrewUserService::class.java)
    }
}
