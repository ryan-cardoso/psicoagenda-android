#!/usr/bin/env bash
set -euo pipefail
mkdir -p ci-resultados/celular ci-resultados/tablet
# Instalação efêmera de CI, isolada por teste com Android Test Orchestrator.
gradle --no-daemon --stacktrace :app:connectedDebugAndroidTest 2>&1 | tee ci-resultados/celular/gradle.log
cp -R app/build/outputs/androidTest-results/connected ci-resultados/celular/
# 1066 dp de largura: exercita a navegação de tablet do aplicativo real.
adb shell wm size 1600x2560
adb shell wm density 240
gradle --no-daemon --stacktrace :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=br.com.psicoagenda.UserJourneyTest 2>&1 | tee ci-resultados/tablet/gradle.log
cp -R app/build/outputs/androidTest-results/connected ci-resultados/tablet/
adb shell wm size reset
adb shell wm density reset
