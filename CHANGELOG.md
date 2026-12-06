# 변경 이력

## 2026-12-06 · 1.4 (versionCode 4)

- `TimelineScreen.kt`에서 캘린더 접기·펼치기 버튼을 앱 헤더에서 캘린더 카드 하단 중앙으로 옮겼습니다. 접힌 상태에서도 버튼을 표시하며, 목록을 스크롤하면 자동으로 접히는 동작을 유지했습니다.

## 2026-12-06 · 1.2 (versionCode 3)

- `TimelineScreen.kt`, `JournalViewModel.kt`, `EntryScreens.kt`에서 기록 카드의 오전·오후 시간, 날짜 이동 및 필터, 달력 자동 접기, 사진 포함 검색, 길게 눌러 여는 빠른 작성 메뉴를 추가했습니다.
- `GoogleSettingsScreen.kt`에 기기 이름 등록 및 수정, 버전 표시, GitHub 업데이트 확인과 다운로드·설치 흐름을 추가했습니다. `ReleaseUpdates.kt`에서 다운로드 파일의 패키지, 버전 코드 및 서명을 검사합니다.
- `JournalSyncEngine.kt`에서 기존 Drive 변경 이력과 사진 형식을 사용하는 수동 백업·복원을 구현했습니다. 새 백업에는 기기 이름, 날짜와 시간, 기록 수가 표시되며 기존 자동 전송 예약은 비활성화했습니다.
- Google 인증 초기화와 백업 복원 확인을 추가했습니다. 테스트 기기에서 사용자 데이터와 구분하는 선택적 테스트 APK 설정과 백업·복원 검증을 추가했습니다.
- `README.md`에 현재 버전과 수동 백업·복원 방식을 반영하고, 최신 릴리스·APK 다운로드 주소를 유지했습니다.
- 단위 테스트 6개와 SM-S908N 계측 테스트 8개를 통과했습니다. 실제 Google 계정 로그인·Drive 백업 및 복원, 카메라 촬영 및 갤러리 선택 완료, 상위 버전 APK 설치는 실기기 검증이 남아 있습니다.

## 2026-12-02 · 1.2 (versionCode 3)

- 기본 및 한국어 `strings.xml`과 `README.md`에서 앱 표시 이름과 한글 표기를 데이오라로 정정했습니다.

- `app/build.gradle.kts`에서 릴리스 서명 정보를 로컬 `keystore.properties`에서 읽도록 설정했습니다. `.gitignore`에 이 파일을 추가했습니다.
- `README.md`에 서명 APK 생성 방법과 기존 앱 인증서 SHA-256 비교 방법을 기록했습니다.

- `settings.gradle.kts`와 IDE 프로젝트 이름을 `dayora`로 변경했습니다.
- 앱 문자열, Android 매니페스트, Compose 테마에서 데이오라(Dayora) 이름을 적용했습니다.
- `app/build.gradle.kts`에서 휴대폰에 설치된 버전 코드 1과 기존 로컬 릴리스 APK의 버전 코드 2보다 높은 3을 설정했습니다. 서명된 릴리스 APK를 `dayora.apk`로 준비하는 작업을 추가했습니다.
- `README.md`를 한글로 작성하고 새 GitHub 저장소의 최신 릴리스, 업데이트 확인 API, APK 다운로드 주소를 기록했습니다.
