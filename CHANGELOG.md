# 변경 이력

## 2026-12-02 · 1.2 (versionCode 3)

- 기본 및 한국어 `strings.xml`과 `README.md`에서 앱 표시 이름과 한글 표기를 데이오라로 정정했습니다.

- `app/build.gradle.kts`에서 릴리스 서명 정보를 로컬 `keystore.properties`에서 읽도록 설정했습니다. `.gitignore`에 이 파일을 추가했습니다.
- `README.md`에 서명 APK 생성 방법과 기존 앱 인증서 SHA-256 비교 방법을 기록했습니다.

- `settings.gradle.kts`와 IDE 프로젝트 이름을 `dayora`로 변경했습니다.
- 앱 문자열, Android 매니페스트, Compose 테마에서 데이오라(Dayora) 이름을 적용했습니다.
- `app/build.gradle.kts`에서 휴대폰에 설치된 버전 코드 1과 기존 로컬 릴리스 APK의 버전 코드 2보다 높은 3을 설정했습니다. 서명된 릴리스 APK를 `dayora.apk`로 준비하는 작업을 추가했습니다.
- `README.md`를 한글로 작성하고 새 GitHub 저장소의 최신 릴리스, 업데이트 확인 API, APK 다운로드 주소를 기록했습니다.
