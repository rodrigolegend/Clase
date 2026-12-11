# Timeclock Assistant

Asistente personal de recordatorios de fichaje. Avisa cuatro veces por día
laborable para que no se te olvide marcar entrada, comida y salida en Time
Clock (Microsoft Dynamics 365).

## Qué hace y qué no hace

**Lo que hace:** te avisa a la hora, por Telegram, con un enlace al portal y
botones para confirmar, postergar u omitir. Guarda lo que confirmas con la hora
real de la acción.

**Lo que no hace, por diseño:**

- No inicia sesión en ningún sistema corporativo.
- No guarda contraseñas, cookies ni tokens de Dynamics.
- No registra marcajes ni simula actividad humana. El fichaje lo haces tú.
- No recupera marcajes vencidos ni registra nada de forma retroactiva.

Confirmar un aviso **no** equivale a declarar un marcaje corporativo exitoso.
El estado `VERIFIED` existe en el modelo de datos pero ningún código lo
produce: está reservado para una futura integración que requeriría
autorización de la empresa.

## Cómo decide cuándo avisar

En lugar de programar cuatro tareas al arrancar, el servicio revisa el estado
cada 30 segundos y decide qué falta. La base de datos es la única fuente de
verdad, con clave única `(fecha local, tipo de evento)`. Consecuencias:

- **Reiniciar no duplica avisos.** La inserción es `INSERT OR IGNORE`, así que
  solo el primer intento gana.
- **Si el servicio estaba caído**, al arrancar compara con el margen de
  tolerancia (`TIMECLOCK_LATE_GRACE`, 15 min por omisión). Dentro del margen
  envía el aviso; fuera lo registra como `MISSED` y no envía nada.
- **Insiste una vez.** Si no confirmas, reenvía a los 10 minutos y se detiene
  tras `TIMECLOCK_MAX_REMINDERS` envíos. Las repeticiones solo ocurren en una
  ventana corta, para que un aviso de la entrada no reaparezca por la tarde.

### Estados de un aviso

| Estado | Significado |
|---|---|
| `NOTIFIED` | El aviso se envió. Nada más. |
| `CONFIRMED` | Confirmaste la acción. No es un marcaje verificado. |
| `VERIFIED` | Comprobado en el portal. Hoy ningún código lo produce. |
| `SKIPPED` | Indicaste que hoy no aplica. |
| `MISSED` | La hora pasó fuera del margen; no se avisó. |

## Instalación en macOS

Requisitos: Java 21 y Maven.

```bash
brew install openjdk@21 maven
cd timeclock-assistant
cp .env.example .env     # rellena los valores
mvn test                 # 21 pruebas, sin red ni escrituras reales
mvn package
java -jar target/timeclock-assistant-0.1.0.jar
```

Sin Telegram configurado el servicio arranca igual, pero los avisos solo van
al log. Útil para la primera prueba.

### Prueba rápida sin esperar a las 9:00

Puedes sobrescribir cualquier valor por línea de comandos. Esto fija la hora de
entrada dos minutos en el pasado para ver el aviso de inmediato:

```bash
java -jar target/timeclock-assistant-0.1.0.jar \
  --timeclock.timezone=UTC \
  --timeclock.schedule.clock-in=$(date -u -v-2M +%H:%M) \
  --timeclock.tick=PT5S
```

## Configurar Telegram

1. Habla con [@BotFather](https://t.me/BotFather), manda `/newbot` y guarda el
   token en `TELEGRAM_BOT_TOKEN`.
2. Escríbele algo a tu bot nuevo.
3. Obtén tu id de chat:
   ```bash
   curl -s "https://api.telegram.org/bot$TELEGRAM_BOT_TOKEN/getUpdates" \
     | grep -o '"id":[0-9-]*' | head -1
   ```
4. Pon ese número en `TELEGRAM_CHAT_ID` y `TELEGRAM_ENABLED=true`.

El servicio **solo atiende a ese chat**: cualquier otro remitente se descarta
sin responder, para que nadie más pueda consultar ni alterar tu jornada.

### Comandos

| Comando | Para qué |
|---|---|
| `/estado` | Horario y estado de hoy |
| `/pausa [hoy\|AAAA-MM-DD] [motivo]` | Suspende los avisos de un día |
| `/vacaciones INICIO FIN [motivo]` | Suspende un rango de fechas |
| `/reanudar [hoy\|AAAA-MM-DD]` | Reactiva los avisos |
| `/suspensiones` | Lista las suspensiones activas |
| `/ayuda` | Resumen de comandos |

## Despliegue en el VPS

Los recordatorios son justo la parte que conviene tener siempre encendida, y no
necesitan sesión corporativa ni navegador. Van bien en un VPS.

```bash
cp .env.example .env     # rellena los valores
docker compose up -d --build
docker compose logs -f
```

El contenedor corre como usuario sin privilegios, se reinicia solo
(`restart: unless-stopped`) y persiste la base de datos en `./data`. La imagen
final no lleva Maven y pesa poco. Memoria limitada a 128 MB de heap.

En el VPS el fichaje lo haces desde el teléfono: el enlace del aviso abre Time
Clock en tu navegador, donde ya tienes sesión. Son dos toques.

## Pruebas

```bash
mvn test
```

21 pruebas con **reloj simulado** (`MutableClock`) y **notificador falso**
(`RecordingNotifier`): ninguna toca la red ni escribe en ningún sistema real.
Cubren los criterios de aceptación: cuatro avisos por día laborable, ninguno en
fin de semana, festivos ni suspensiones; reinicio sin duplicados; margen de
tolerancia; repeticiones acotadas; y que confirmar registra la hora real sin
declarar un marcaje verificado.

## Seguridad

- El único secreto es el token del bot de Telegram, que es personal. Vive en
  `.env`, que está en `.gitignore`.
- Los logs no incluyen el token, el id de chat ni datos corporativos.
- `.gitignore` excluye además perfiles de navegador y archivos de sesión. Si
  alguna vez se guarda una sesión corporativa, es una credencial y no debe
  entrar al repositorio.
- La base de datos solo contiene horas de avisos y tus confirmaciones.

## Estado y límites conocidos

Esto es la fase 1: recordatorios. Las integraciones de escritura en el portal
están **sin implementar**, no solo desactivadas.

Pendiente de verificar contigo:

- Horario contractual real, festivos y política de vacaciones de tu cuenta.
- Si tu cuenta tiene objetivo de jornada o cierre automático. La captura de
  referencia era de otra cuenta, exenta de fichaje diario, y sus reglas no se
  pueden dar por válidas para la tuya.

Si en el futuro se añade marcaje automático, necesita autorización de la
empresa, debe verificar el estado real en el portal y debe reflejar asistencia
real. El modelo de datos ya distingue los tres niveles (avisado, confirmado,
verificado) justo para eso.
