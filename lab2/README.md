# CrackHash

Менеджер принимает запросы, разбивает задачу на части и отправляет воркерам.  
Воркеры перебирают строки в заданном диапазоне и возвращают найденные совпадения.
MongoDB Replica Set для хранение состояния запросов и частей задач(1 primary + 2 secondary)
RabbitMQ доставка задач и результатов вычисления между компонентами.

## Архитектура

Система состоит из следующих компонентов:

- **manager** - REST API, управление задачами и агрегация результатов
- **worker** - выполнение перебора строк
- **requests** - общие DTO и XML-модели для обмена данными

## API менеджера

Менеджер предоставляет внешний REST API для клиентов

1. Получить MD5Hash строки

   GET /api/hash/getHash?val=123456

Ответ
```bash
"hash": "hash"
```
2. Создание задачи

   POST /api/hash/crack
```bash
{
"hash": "674f3c2c1a8a6f90461e8a66fb5550ba",
"maxLength": "maxLength"
}
```
Ответ
```bash
"requestId": "uuid"
```
3. Получение статуса задачи

   GET /api/hash/status?requestId=uuid

Ответ
```bash
  "status": "IN_PROGRESS",
  "percent": "percent"
  "timeLefts": "time"
  "result": []
```

## Статусы задач

1. **CREATED** - задача создана и еще не началась
2. **QUEUED** - задача разделена на части для воркеров и отправляется в RabbitMQ
3. **IN_PROGRESS** - задача выполняется
4. **HALF_READY** - только часть воркеров завершила работу корректно
5. **READY** - задача полностью завершена


## Запуск с Docker
```bush
docker compose up --build
```
- Менеджер: http://localhost:8080/index
- RabbitMQ Management UI: http://localhost:15672 (user / password)

## Схема
![Схема архитектуры](shema.drawio.png)
