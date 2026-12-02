# 데이도라(Dayora)

데이도라는 날짜별로 일기와 사진을 기록하는 안드로이드 앱입니다. 달력에서 날짜별 기록을 찾아보거나 제목과 본문을 검색할 수 있습니다. Google 계정을 연결하면 Google Drive로 일기와 원본 사진을 동기화할 수 있습니다.

## 업데이트와 다운로드

- 새 버전은 [Dayora 최신 릴리스](https://github.com/hopeone/dayora/releases/latest)에서 확인하세요.
- 배포 파일은 [dayora.apk](https://github.com/hopeone/dayora/releases/latest/download/dayora.apk)입니다.
- 기존 티모라에서 업데이트할 때는 기존 앱 위에 설치하세요. Android는 패키지명과 서명 인증서가 일치해야 기존 앱을 업데이트할 수 있습니다.
- 직접 업데이트를 확인하는 경우 [GitHub 릴리스 API](https://api.github.com/repos/hopeone/dayora/releases/latest)에서 최신 릴리스 정보를 확인할 수 있습니다.

## 개발 및 빌드

Android Studio에서 프로젝트를 열고 Gradle을 동기화합니다. Windows에서는 아래 명령으로 릴리스 빌드와 단위 테스트를 실행할 수 있습니다.

```powershell
.\gradlew.bat :app:assembleRelease :app:testDebugUnitTest
```

## 릴리스 APK 서명

프로젝트 최상위의 `keystore.properties`에서 `storePassword`와 `keyPassword`를 직접 입력합니다. 키스토어 위치와 키 별칭은 각각 `storeFile`과 `keyAlias`에서 확인할 수 있습니다. 이 파일은 Git에서 제외됩니다.

```powershell
.\gradlew.bat :app:prepareReleaseApk
```

서명 정보가 모두 입력되면 `app/build/outputs/distribution/dayora.apk`가 생성됩니다. APK를 배포하기 전에 Android SDK Build Tools의 `apksigner`로 서명을 검증합니다.

```powershell
apksigner verify --print-certs app/build/outputs/distribution/dayora.apk
```

출력의 `Signer #1 certificate SHA-256 digest`가 기존 배포 APK와 휴대폰 설치 APK에서 확인한 아래 지문과 모두 일치해야 합니다.

```text
5b88d644eaf3dd1917541818f3a75cb81b378848854f1054be42a466df71968f
```

