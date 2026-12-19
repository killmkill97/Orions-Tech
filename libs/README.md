# 로컬 개발 의존성

Minecraft 1.21.1 NeoForge용 JAR를 이 폴더에 아래 파일명으로 넣습니다. 외부 모드 JAR는 Git에서 제외합니다.

| 파일 | 개발 환경에서의 용도 |
| --- | --- |
| `gridengineering-1.4.4.1.jar` | 컴파일 및 실행 |
| `fusion-1.3.16-neoforge-mc1.21.1.jar` | 컴파일 및 실행 |
| `emi-1.1.24+1.21.1+neoforge.jar` | 컴파일 및 실행 |
| `appliedenergistics2-19.2.20.jar` | 컴파일 및 기본 실행 |
| `guideme-21.1.22.jar` | AE2와 함께 실행할 때 필요 |

Gradle에 `-PwithoutAe2`를 전달하면 개발 실행 시 AE2와 GuideME를 로드하지 않습니다. 이 경우에도 컴파일에는 AE2 JAR가 필요합니다. Jade와 KubeJS의 컴파일 의존성은 Gradle이 가져옵니다.

Kmutliblock과 Spaced Core는 `src/integrated/`에서 직접 컴파일하므로 별도 JAR가 필요하지 않습니다.

버전은 [gradle.properties](../neoforge-1.21.1/gradle.properties)와 [build.gradle](../neoforge-1.21.1/build.gradle)에 지정되어 있습니다. [Fusion 배포 파일](https://www.curseforge.com/minecraft/mc-mods/fusion-connected-textures/files/9070353)과 [EMI 배포 파일](https://modrinth.com/mod/emi/version/1.1.24%2B1.21.1%2Bneoforge)을 참고하세요.
