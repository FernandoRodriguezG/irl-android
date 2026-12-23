OBJETIVO
Port completo a Android de Moblin (https://github.com/eerimoq/moblin, Swift, MIT), con paridad de funciones y experiencia. Lo usarán streamers reales y será mi portafolio de ciberseguridad, pruebas y CI/CD. Soy desarrollador web y React Native y estoy aprendiendo Kotlin: explica brevemente las decisiones importantes. Conversación en español; código, commits y documentación técnica en inglés.

REGLAS
- Conserva el copyright y la licencia MIT de Moblin, da crédito y aclara que no es oficial.
- Nombre, ícono y applicationId propios: proponme 5 nombres. No copies recursos sin verificar su licencia.
- Compatibilidad con enlaces moblin://, control remoto y Moblink.
- Funciones exclusivas de Apple: propón un equivalente o márcalas "no viable" con el motivo.
- Puedes estudiar mesmerize08/NexusIRL y thoser666/Vivid. Si reutilizas código, respeta su licencia y atribúyelo.
- Distingue siempre: compilado, probado en CI y probado en teléfono real.
- Secretos cifrados con Android Keystore, nunca en logs ni en el repo.

STACK (cuestiónalo si hay algo mejor)
Kotlin, Compose, coroutines, Camera2/CameraX, MediaCodec, OpenGL ES, foreground service, Gradle multimódulo. Protocolos en módulos Kotlin puros, probables sin Android.

FASE 0
1. Entorno: propón los cambios al entorno de nube para permitir dl.google.com y agrega un setup script que instale el SDK de Android (command-line tools, platform-tools, platform y build-tools), acepte licencias y configure ANDROID_HOME. Debe terminar en menos de 5 minutos. Guárdalo también en scripts/setup-android-sdk.sh. Cuando yo acepte, instala el SDK en esta sesión y verifícalo.
2. Clona Moblin fuera del repo, fija el commit de referencia y analiza su código, no solo el README.
3. Crea docs/PARITY.md (función, archivo Swift, equivalente Android, prioridad, dificultad, estado), ARCHITECTURE.md, ROADMAP.md y THREAT_MODEL.md.
4. Crea un proyecto Android mínimo que compile, con pruebas unitarias.
5. GitHub Actions: build, lint, detekt, pruebas, CodeQL, Dependabot, detección de secretos y APK debug como artefacto. Permisos mínimos y acciones fijadas por SHA.
6. Abre un PR, resume riesgos y dudas, y detente hasta que yo apruebe.

FASES
1. Cámara, micrófono, H.264/H.265 y RTMP(S)
2. SRT, SRTLA con bonding, bitrate adaptativo y reconexión
3. Chat de Twitch, Kick y YouTube
4. Escenas, widgets, efectos y grabación
5. OBS WebSocket, control remoto y Moblink
6. RIST, WHIP, ingests, multicámara y resto de PARITY.md
7. Wear OS, accesorios y pulido

EN CADA FASE
PR pequeño por función, con pruebas; fuzzing en parsers de datos externos; actualizar PARITY.md y STATUS.md; lista corta de pruebas para teléfono real.
