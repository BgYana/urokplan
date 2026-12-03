# Приложение для преподавателей и учеников

Учебный проект на Kotlin для ведения расписания, домашних заданий, оценок и учёта оплаченных занятий. Преподаватели и ученики находят друг друга по публичному ID и подтверждают связь. Родители получают доступ к учебным и финансовым данным своих детей, кроме личной обратной связи ребёнка о занятии.

Backend разделён на шесть микросервисов: identity, relationships, courses, scheduling, billing и learning. Внешний REST API доступен через Nginx gateway, синхронные межсервисные вызовы используют gRPC, изменения посещаемости доставляются в billing через Kafka.


## Документация

| Документ | Назначение |
|---|---|
| [Полное техническое задание](docs/requirements/README.md) | Требования ко всему продукту, роли, бизнес-правила и UML |
| [Первая лабораторная](docs/lab1/README.md) | Обязательный объём бэкенда, API и критерии приёмки |
| [Лабораторная №3](docs/lab3/README.md) | Корутины в загрузке расписания, ограничения, проверки и эксперимент |
| [Архитектура](docs/architecture.md) | Границы модулей, зависимости и владение данными |
| [Диаграмма вариантов использования](#основные-варианты-использования) | Связи пользователей, оплата через банк и домашние задания |

## Основные решения

- Много преподавателей, родителей, учеников; один аккаунт может иметь несколько ролей.
- Вход по логину и паролю. Подтверждение email отложено (TODO).
- Учёт оплаты в единицах занятий по паре «ученик — курс»; покупка запускается из приложения через mock-оплату СБП без ручного подтверждения преподавателем. Курс принадлежит одному преподавателю.
- ДЗ поддерживают текст и ссылки.
- Занятия и серии группового курса создаются только для целой группы с обязательным `groupId`. Для индивидуального курса группа не указывается, а участник ровно один. Поле `participants` у группового занятия позволяет переопределить цены, но не выбрать часть группы.
- Приложение хранит ссылку на внешний звонок, но не реализует видеосвязь.

## Основные варианты использования

![Диаграмма вариантов использования](docs/diagrams/use-case.png)

## Реализовано

- Запуск шести Ktor-сервисов, gateway, PostgreSQL и Kafka через Docker Compose.
- Отдельные БД и пользователи сервисов, protobuf/gRPC-контракты.
- Transactional outbox посещаемости, идемпотентный Kafka consumer и защита от устаревших событий.
- Восстановление операций изменения групп после потери gRPC-ответа.
- Миграции Liquibase и подключение Exposed через HikariCP.
- Локальная проверка gateway `GET /health` и независимая готовность каждого сервиса через внутренний `GET /api/health`.
- Регистрация и вход с ролями, Argon2id-хешированием пароля и серверными Bearer-сессиями.
- Защищённый профиль `GET /api/me` и отзыв текущей сессии через logout.
- Защищённый поиск минимального профиля по точному публичному ID без раскрытия логина.
- Запросы учебных и родительских связей, подтверждение и отклонение адресатом, списки активных связей, прекращение и восстановление с сохранением истории.
- Курсы преподавателя, индивидуальный и групповой формат, персональные цены, участие учеников и группы с историей состава.
- Календарь, разовые и еженедельные занятия, проверка пересечений, переносы, отмены и история посещаемости.
- Конкурентная загрузка справочных данных расписания через отменяемые gRPC future, общий лимит запросов и бюджет времени.
- Mock-платежи за единицы занятий, баланс, долги, списания, прогноз покрытия и компенсирующие корректировки.
- Домашние задания без файлов, черновики и история попыток, проверки, оценки занятий и приватная обратная связь.
- OpenAPI и Swagger UI.

## Технологии

| Область | Решение |
|---|---|
| Сервер | Kotlin/JVM, Ktor |
| Сборка | Gradle Kotlin DSL, Gradle Wrapper |
| Данные | PostgreSQL |
| Миграции | Liquibase |
| API | REST, JSON, kotlinx.serialization, OpenAPI, Swagger UI |
| Тесты | JUnit, kotlin.test, Ktor testApplication, Testcontainers |
| Локальная инфраструктура | Docker Compose |


## Запуск и ручная проверка

### 1. Чистый запуск

Новая конфигурация использует volume `microservices-postgres-data` с шестью БД.

```bash
docker compose up --build --wait --wait-timeout 180

export BASE_URL=http://localhost:8080
curl --fail-with-body --silent --show-error "$BASE_URL/health" | jq
```

Swagger UI доступен по адресу <http://localhost:8080/swagger>.

`GET /health` отвечает сам Nginx: он проверяет доступность gateway, не обращаясь к identity или другим сервисам. Старый внешний `/api/health` больше не проксируется в identity и возвращает `404`. Swagger описывает локальную проверку gateway.

У всех шести сервисов есть собственный `/api/health` на внутреннем HTTP-порту 8080. Общий Compose healthcheck вызывает этот адрес через `curl` внутри каждого контейнера. Он проверяет локальную БД, зарегистрированную дополнительную готовность и отсутствие начавшейся остановки. У billing дополнительная проверка — `AttendanceConsumer.isHealthy()`; у scheduling publisher пока отдельно не учитывается. Готовность сервиса не означает доступность всех его удалённых зависимостей.

Статусы видны независимо в `docker compose ps`: `healthy`, `unhealthy` или `starting`. `--wait` ожидает готовности всех запускаемых сервисов; gateway не отключается из-за состояния одного из них. Статус `unhealthy` сам по себе не перезапускает контейнер: `restart: unless-stopped` действует при завершении процесса.

Для диагностики отдельного сервиса:

```bash
docker compose ps
docker compose exec -T billing curl --fail --silent --show-error --max-time 3 http://127.0.0.1:8080/api/health
docker compose logs billing
```

При нормальной работе billing возвращает `{"status":"UP","database":"UP","service":"billing"}` с HTTP `200`; неготовность даёт HTTP `503`. Снаружи опубликован только порт gateway, готовность сервисов проверяется во внутренней сети/контейнерах.

После изменения посещаемости финансовый перерасчёт выполняется с небольшой задержкой через Kafka. Недоступность Kafka не отменяет сохранённую посещаемость: событие остаётся в outbox до успешной отправки. Повторы и старые версии события не вызывают повторного списания/возврата.

При сетевом сбое изменение группы может кратковременно быть незавершённым. Courses сохраняет операцию, scheduling запоминает её результат; recovery worker завершает её после восстановления. Для сохранённой операции без подтверждённого результата сервер возвращает `202 Accepted`, `operationId`, `statusUrl` и заголовки `Location`/`Retry-After`. Владельцу курса доступен `GET /api/group-operations/{operationId}`: `PENDING` — ожидание завершения, `DONE` — успех, `CONFLICT` с `errorCode: schedule_conflict` — бизнес-отказ. Обычные завершённые запросы сохраняют ответы `201/204`, немедленный конфликт — `409`. Другие конфликтующие изменения курса получают `409 group_operation_in_progress` до завершения операции.

Ошибка одной операции не прерывает обработку остальных. Worker выбирает сначала ещё не пробовавшиеся операции, затем те, для которых попытка была раньше всего; постоянно сбоящие записи не занимают каждый пакет целиком.

gRPC-вызовы ограничены deadline 2 секунды. Read-only запрос допускает один повтор в пределах этого времени; произвольные изменяющие запросы автоматически не повторяются. Недоступность зависимости возвращает `503`, timeout — `504`, неверная сессия — `401`.

`GET /api/lessons` загружает уникальные курсы и один пакет видимых аккаунтов конкурентно. Для всех загрузок одного экземпляра scheduling действует общий лимит `SCHEDULE_COURSE_CONCURRENCY` (по умолчанию `4` активных чтения курса). Этап получения этих внешних данных, включая очередь, ограничен `SCHEDULE_LOAD_TIMEOUT_MS` (по умолчанию `5000` мс). Это не таймаут всего HTTP-запроса. Параметры передаются в scheduling через Compose; например, `SCHEDULE_COURSE_CONCURRENCY=6 docker compose up -d scheduling` меняет лимит.

Отдельный воспроизводимый эксперимент ЛР №3 запускается командой `./gradlew :scheduling:scheduleLoadingExperiment --console=plain`. В контрольном запуске медианное время последовательной загрузки составило **1027,79 мс**, конкурентной — **207,65 мс** (около **4,95×**). Условия: четыре уникальных курса, один пакет аккаунтов, реальный localhost gRPC и задержка каждого ответа 200 мс. Методика и границы выводов — в [документации ЛР №3](docs/lab3/README.md).

### 2. Аккаунты и учебная связь

Создадим преподавателя и ученика, выполним вход и сохраним публичные ID и Bearer-токены:

```bash
TEACHER=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/auth/register" \
  -H 'Content-Type: application/json' \
  -d '{"login":"manual-teacher","displayName":"Manual Teacher","password":"strong-password","roles":["TEACHER"],"billingTimeZone":"Europe/Moscow"}')

STUDENT=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/auth/register" \
  -H 'Content-Type: application/json' \
  -d '{"login":"manual-student","displayName":"Manual Student","password":"strong-password","roles":["STUDENT"],"billingTimeZone":"Europe/Moscow"}')

TEACHER_ID=$(jq -r '.publicId' <<<"$TEACHER")
STUDENT_ID=$(jq -r '.publicId' <<<"$STUDENT")

TEACHER_TOKEN=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"login":"manual-teacher","password":"strong-password"}' | jq -r '.accessToken')

STUDENT_TOKEN=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"login":"manual-student","password":"strong-password"}' | jq -r '.accessToken')

curl --fail-with-body --silent --show-error "$BASE_URL/api/me" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | jq
```

Преподаватель отправляет запрос на учебную связь, ученик принимает его:

```bash
CONNECTION_REQUEST=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/learning-connections/requests" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"targetPublicId\":\"$STUDENT_ID\",\"actingAs\":\"TEACHER\"}")

CONNECTION_REQUEST_ID=$(jq -r '.id' <<<"$CONNECTION_REQUEST")

curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/learning-connections/requests/$CONNECTION_REQUEST_ID/accept" \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq
```

### 3. Курс, ученик и короткое занятие

Создадим индивидуальный курс, добавим ученика с ценой `100000` минимальных денежных единиц и запланируем минутное занятие. Начало должно находиться в будущем, поэтому команда добавляет две минуты к текущему времени:

```bash
COURSE=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/courses" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"title":"Manual Math","subject":"Mathematics","format":"INDIVIDUAL","callLink":"https://meet.example.org/manual"}')

COURSE_ID=$(jq -r '.id' <<<"$COURSE")

curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/courses/$COURSE_ID/enrollments" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"studentPublicId\":\"$STUDENT_ID\",\"priceMinor\":100000}" | jq

LESSON_START=$(date -u -d '2 minutes' '+%Y-%m-%dT%H:%M:%SZ')

LESSON=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/lessons" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"courseId\":\"$COURSE_ID\",\"startsAt\":\"$LESSON_START\",\"durationMinutes\":1,\"participants\":[{\"studentPublicId\":\"$STUDENT_ID\"}]}")

LESSON_ID=$(jq -r '.id' <<<"$LESSON")
```

### 4. Mock-оплата

Создадим платёж на две единицы. До результата он имеет статус `PENDING` и не меняет баланс:

```bash
PAYMENT=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/payments" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"courseId\":\"$COURSE_ID\",\"studentPublicId\":\"$STUDENT_ID\",\"units\":2}")

PAYMENT_ID=$(jq -r '.id' <<<"$PAYMENT")
PROVIDER_PAYMENT_ID=$(jq -r '.providerPaymentId' <<<"$PAYMENT")
jq '{id, status, providerName, providerPaymentId, confirmationUrl}' <<<"$PAYMENT"

curl --fail-with-body --silent --show-error \
  "$BASE_URL/api/payments/$PAYMENT_ID" \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq
```

В Swagger или консоли имитируем успешный ответ платёжного провайдера, затем отдельно читаем состояние платежа:

```bash
curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/mock-payments/$PROVIDER_PAYMENT_ID/result" \
  -H 'Content-Type: application/json' \
  -d '{"outcome":"SUCCESS"}' | jq

curl --fail-with-body --silent --show-error \
  "$BASE_URL/api/payments/$PAYMENT_ID" \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq

curl --fail-with-body --silent --show-error \
  "$BASE_URL/api/courses/$COURSE_ID/students/$STUDENT_ID/payment-summary" \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq
```

Для проверки отказа создаем ещё один платёж с `{"outcome":"FAILURE"}`. Баланс после такого результата не изменится.

### 5. Домашнее задание и проверка

Преподаватель создаёт задание к занятию. Дедлайн намеренно находится в прошлом, поэтому сдача будет отмечена как поздняя:

```bash
DEADLINE=$(date -u -d '1 hour ago' '+%Y-%m-%dT%H:%M:%SZ')

ASSIGNMENT=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/assignments" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"lessonId\":\"$LESSON_ID\",\"text\":\"Solve exercises 1-3\",\"links\":[\"https://example.org/task\"],\"deadline\":\"$DEADLINE\",\"targetStudentPublicIds\":[\"$STUDENT_ID\"]}")

ASSIGNMENT_ID=$(jq -r '.id' <<<"$ASSIGNMENT")

curl --fail-with-body --silent --show-error \
  -X PUT "$BASE_URL/api/assignments/$ASSIGNMENT_ID/submissions/draft" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"text":"My solution","links":["https://example.org/answer"]}' | jq

SUBMISSION=$(curl --fail-with-body --silent --show-error \
  -X POST "$BASE_URL/api/assignments/$ASSIGNMENT_ID/submissions" \
  -H "Authorization: Bearer $STUDENT_TOKEN")

SUBMISSION_ID=$(jq -r '.id' <<<"$SUBMISSION")
jq '{id, status, submittedLate}' <<<"$SUBMISSION"

curl --fail-with-body --silent --show-error \
  -X PUT "$BASE_URL/api/submissions/$SUBMISSION_ID/review" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"decision":"ACCEPTED","comment":"Correct solution","score":9}' | jq

curl --fail-with-body --silent --show-error \
  "$BASE_URL/api/assignments/$ASSIGNMENT_ID/submissions" \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq
```

### 6. Оценка занятия и приватная обратная связь

Оценка и feedback доступны после завершения занятия. Команды ниже при необходимости ждут оставшееся время, после чего преподаватель выставляет учебную оценку, а ученик отдельно сохраняет настроение, сложность и личный комментарий:

```bash
LESSON_END_EPOCH=$(($(date -u -d "$LESSON_START" '+%s') + 60))
NOW_EPOCH=$(date -u '+%s')
if (( NOW_EPOCH <= LESSON_END_EPOCH )); then
  sleep $((LESSON_END_EPOCH - NOW_EPOCH + 1))
fi

curl --fail-with-body --silent --show-error \
  -X PUT "$BASE_URL/api/lessons/$LESSON_ID/participants/$STUDENT_ID/attendance" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"status":"PRESENT","reason":"Manual smoke test"}' | jq

curl --fail-with-body --silent --show-error \
  -X PUT "$BASE_URL/api/lessons/$LESSON_ID/participants/$STUDENT_ID/assessment" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"score":8,"comment":"Good progress"}' | jq

curl --fail-with-body --silent --show-error \
  -X PUT "$BASE_URL/api/lessons/$LESSON_ID/feedback" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"mood":4,"difficulty":3,"comment":"The pace was comfortable"}' | jq

curl --fail-with-body --silent --show-error \
  "$BASE_URL/api/assessments?courseId=$COURSE_ID&studentPublicId=$STUDENT_ID" \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq

curl --fail-with-body --silent --show-error \
  "$BASE_URL/api/lessons/$LESSON_ID/feedback" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | jq
```