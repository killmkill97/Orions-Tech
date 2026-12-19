# Orion's Tech

Minecraft **1.21.1**에서 광물 정제, 화학 공정, 전력망, 멀티블록 자동화와 우주 개발을 다루는 NeoForge 모드입니다.

## 빌드

1. JDK 21과 PowerShell을 준비합니다. Windows 이외의 환경에서는 `pwsh`가 필요합니다.
2. [개발 의존성 목록](libs/README.md)에 있는 JAR를 저장소 루트의 `libs/`에 넣습니다.
3. Windows에서는 프로젝트 루트에서 아래 명령을 실행합니다.

```powershell
# 활성 개발 버전 빌드
.\dev.ps1 all build

# 개발 클라이언트 실행
.\dev.ps1 neoforge runClient
```

Linux와 macOS에서는 `neoforge-1.21.1/` 디렉터리에서 `./gradlew build`를 실행합니다. 빌드 결과는 `neoforge-1.21.1/build/libs/`에 생성됩니다.

## 소스와 사용법

- [기계와 시스템](neoforge-1.21.1/src/main/java/) 및 [모델·텍스처·번역·레시피](neoforge-1.21.1/src/main/resources/)
- [통합 멀티블록과 우주 개발 코드](neoforge-1.21.1/src/integrated/)에 포함된 Kmutliblock과 Spaced Core는 Orion's Tech와 함께 컴파일됩니다. 모드 ID는 `orionstech`입니다.
- [슬롯 필터 사용법](SLOT_FILTERS.md) · [KubeJS 레시피 예제](docs/kubejs/orionstech_recipes.js)

## 용광로 회귀 검증

`neoforge-1.21.1/run/client/saves/OrionFurnaceVerification`에 개발 월드 복사본을 준비한 후 `./dev.ps1 neoforge runClient -PverifyFurnace -x createMinecraftArtifacts`를 실행합니다.
검증 코드는 이 폴더명에서만 활성화되며 입력을 철 1개와 석탄 2개로 설정하고 제련 결과를 `FURNACE_VERIFY` 로그로 기록합니다.
`-PverifyFurnaceInternal`을 추가하면 복사본 구조의 출력 버스를 내화 벽돌로 교체해 내부 출력 슬롯을 검증합니다.

## 기존 월드 이전

이 버전의 OT로 월드를 열면 기존 `kmutliblock:` 해치·버스·코일·컨트롤러와 아이템은 청크나 인벤토리를 읽을 때 자동으로 OT ID에 연결된다. SHV는 EV로, CHV는 IV로, PLV는 LuV로 이전된다. 이전 버전에서 해치 자리가 이미 공기로 저장됐다면 해치 데이터가 남은 백업을 사용한다.

Spaced Core 차원 폴더나 월드 데이터팩의 ID도 함께 이전하려면 게임과 서버를 종료한 뒤, 프로젝트 루트에서 Python 3.9 이상으로 복사본을 변환한다. 두 번째 인수는 아직 존재하지 않는 새 폴더여야 한다.

```powershell
python tools/world-migration/MigrateIntegratedWorld.py "D:/Minecraft/saves/기존 월드" "D:/Minecraft/saves/통합 월드"
```

변환 대상은 청크·엔티티·플레이어·저장 데이터의 명시적 ID, 차원 폴더, 월드에 포함된 데이터팩이다. 게임 폴더의 별도 스크립트 디렉터리는 같은 명령에 `--scripts`를 붙여 복사할 수 있다. 문자열을 실행 중에 조합하는 사용자 스크립트의 ID는 직접 확인해야 한다. 지원하지 않는 청크 압축이나 목적지 충돌은 오류로 표시하고 작업용 복사본을 폐기한다. 결과 월드는 단독 OT JAR와 기존 외부 의존성을 사용하는 프로필에서 연다.

## 라이선스

Orion's Tech는 [GNU GPL v3.0 이상](LICENSE)으로 배포합니다. [Grid Engineering에서 가져온 코드의 MIT 공지](neoforge-1.21.1/src/main/resources/META-INF/licenses/Grid-Engineering-MIT.txt)를 함께 제공합니다.
