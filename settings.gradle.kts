pluginManagement {
    // R8 버전 고정 — AGP 9.3.2 내장 R8 9.3.16은 long 레지스터 쌍을 덮어써 VerifyError(실행 중 크래시)를
    // 낼 수 있다(https://issuetracker.google.com/issues/573664753). 같은 계열 수정판 9.3.35를 대신 쓴다.
    // AGP를 올릴 때: 새 AGP 내장 R8이 수정판(9.3.35·9.4.34·9.5.28) 이상이면 이 buildscript 블록을 지우고,
    // 아직이면 새 AGP와 같은 계열의 수정판으로 바꾼다(AGP 9.4 → r8:9.4.34, 9.5 → r8:9.5.28).
    // 확인 절차: docs/release/r8-version-pin.md (로컬 문서)
    buildscript {
        repositories {
            google()
            mavenCentral()
        }
        dependencies {
            classpath("com.android.tools:r8:9.3.35")
        }
    }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://devrepo.kakao.com/nexus/content/groups/public/") } // kakao login
        maven { url = uri("https://devrepo.kakao.com/nexus/repository/kakaomap-releases/") } //kakao map

    }
}

rootProject.name = "Slug"
include(":app")
 