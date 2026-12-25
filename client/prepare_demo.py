#!/usr/bin/env python3
"""Подготовка аккаунтов, курсов и заданий через REST API без изменения чужих данных."""

import argparse
import json
from datetime import datetime, timedelta, timezone
from urllib.request import Request, urlopen


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--server", default="http://localhost:8080")
    args = parser.parse_args()
    server = args.server.rstrip("/")
    suffix = datetime.now().strftime("%m%d_%H%M%S")
    password = "Demo-password-123"

    def request(method, path, body=None, token=None):
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        data = None if body is None else json.dumps(body).encode()
        with urlopen(Request(server + path, data=data, headers=headers, method=method), timeout=20) as response:
            payload = response.read()
            return json.loads(payload) if payload else None

    def timestamp(value):
        return value.isoformat(timespec="seconds").replace("+00:00", "Z")

    print(f"Сервер: {server}\nПароль всех созданных аккаунтов: {password}\n")
    for pair in (1, 2):
        accounts = {}
        for role, name in (("TEACHER", "Преподаватель"), ("STUDENT", "Ученик")):
            login = f"{role.lower()}_{pair}_{suffix}"
            account = request("POST", "/api/auth/register", {
                "login": login, "displayName": f"{name} {pair}", "password": password, "roles": [role],
            })
            session = request("POST", "/api/auth/login", {"login": login, "password": password})
            accounts[role] = (account, session["accessToken"])
            print(f"{name} {pair}: {login}\n  Публичный ID: {account['publicId']}")
        student, student_token = accounts["STUDENT"]
        _, teacher_token = accounts["TEACHER"]
        connection = request("POST", "/api/learning-connections/requests", {
            "targetPublicId": student["publicId"], "actingAs": "TEACHER",
        }, teacher_token)
        request("POST", f"/api/learning-connections/requests/{connection['id']}/accept", token=student_token)
        course = request("POST", "/api/courses", {"title": "Математика", "subject": "Математика", "format": "INDIVIDUAL"}, teacher_token)
        request("POST", f"/api/courses/{course['id']}/enrollments", {"studentPublicId": student["publicId"], "priceMinor": 100000}, teacher_token)
        start = datetime.now(timezone.utc) + timedelta(minutes=2)
        lesson = request("POST", "/api/lessons", {
            "courseId": course["id"], "startsAt": timestamp(start), "durationMinutes": 1,
            "participants": [{"studentPublicId": student["publicId"]}],
        }, teacher_token)
        request("POST", "/api/lessons", {
            "courseId": course["id"], "startsAt": timestamp(start + timedelta(hours=1)), "durationMinutes": 60,
            "participants": [{"studentPublicId": student["publicId"]}],
        }, teacher_token)
        for text, submitted in (("Решите уравнение x² − 5x + 6 = 0. Покажите ход решения.", False), ("Вычислите 2 + 2. Работа для проверки преподавателем.", True)):
            assignment = request("POST", "/api/assignments", {
                "lessonId": lesson["id"], "text": text, "targetStudentPublicIds": [student["publicId"]],
            }, teacher_token)
            if submitted:
                request("PUT", f"/api/assignments/{assignment['id']}/submissions/draft", {"text": "2 + 2 = 4"}, student_token)
                request("POST", f"/api/assignments/{assignment['id']}/submissions", token=student_token)
        print(f"  Курс: {course['id']}\n  Короткое занятие закончится в {timestamp(start + timedelta(minutes=1))} (UTC).\n")
    print("Данные готовы. Для регистрации и связи с нуля создайте дополнительные аккаунты через приложение.")


if __name__ == "__main__":
    main()
