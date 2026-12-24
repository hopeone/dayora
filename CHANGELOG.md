# 변경 이력

## 2026-12-25 · 1.8 (versionCode 8)

- TimelineScreen.kt에서 목록 스크롤에 따른 자동 접힘을 제거하고 달력과 필터 아래에 기록 헤더를 고정했습니다. 달력은 버튼으로 접고 펼칠 수 있습니다.
- TimelinePositions.kt에서 고정 헤더를 제외해 날짜와 월을 선택하면 해당 날짜 제목으로 이동하도록 조정했습니다.
- TimelineNavigationTest.kt와 TimelineCalendarTest.kt에 변경된 목록 위치와 스크롤 후 달력 고정 검사를 반영했습니다. app/build.gradle.kts의 버전을 1.8(8)로 올렸습니다.

## 2026-12-25 · 1.7 (versionCode 7)

- Color.kt, Theme.kt, Type.kt에 인디고 슬레이트 팔레트와 Pretendard 세 굵기, 고정 폭 숫자 설정을 적용했습니다.
- TimelineScreen.kt에 접힌 달력의 연월 표시, 오늘 칩, 일요일 강조색과 모서리 12dp의 정사각형 썸네일을 적용했습니다. 검색과 설정에 ic_search.xml, ic_settings.xml 아이콘을 사용합니다.
- app/build.gradle.kts와 debug/res/values/strings.xml에서 일반 디버그 앱을 Dayora Dev(.debug)로 분리하고 기존 .uitest 옵션을 유지했습니다.
- TimelineCalendarTest.kt와 ExampleInstrumentedTest.kt의 색상, 접힌 달력과 패키지명 검사를 갱신했습니다.

## 2026-12-06 · 1.5 (versionCode 5)

- `Color.kt`와 `Theme.kt`에 밝은 배경·흰색 카드·파란 강조색과 본문 및 보조 글자색을 정의했습니다. 다크 모드의 기존 팔레트와 동적 색상을 유지했습니다.
- `TimelineScreen.kt`에서 카드 테두리, 파란색 작성 버튼과 날짜 필터의 선택 상태를 테마 색상에 연결했습니다. 캘린더 하단 접기·펼치기 버튼과 스크롤 자동 접기를 유지했습니다.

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
