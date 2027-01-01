# Library Management System

A **Java application** for managing books, users, and borrowing records, with a console menu and a web page served by the same program — built to practice core **Object-Oriented Programming (OOP)** principles.

## [▶ Open the live demo](https://khanhdoan4106.github.io/Java-Library-Management/)

[![The library page: book list, lending form, loan slips and activity log](docs/screenshot.png)](https://khanhdoan4106.github.io/Java-Library-Management/)

Opened from the Java program, the page calls the real API. On GitHub Pages it runs alone, with the same classes rewritten in JavaScript, plus buttons that skip days so you can try overdue books.

## Overview

This project simulates a small library system where users can borrow and return books, while the system tracks availability, due dates, and overdue records. It is not intended as a production application, but as a hands-on exercise in class design, inheritance, and interfaces in Java.

## Features

- Add and remove books
- Search by title or author, ignoring case and Vietnamese accents (`lap trinh` finds `Lập trình`)
- Display all books and their availability
- Add users and view their currently borrowed books
- Borrow and return books
- Track and report overdue books, with a fine of 2,000đ per late day
- Reserve a printed book when every copy is out. Requests are served in order: the next copy that comes back is held 3 days for the first reader in the queue, then passes to the next one
- Renew a loan up to twice, unless it is late or someone is waiting for the book
- Borrowing history for each user, with suggestions taken from readers who borrowed the same books
- Report: most borrowed books, share of on-time returns, total fines
- One user cannot borrow the same book twice, or hold more than 5 books at once
- Activity log of every loan, return, renewal and reservation, kept in the browser (last 200 lines)
- Web page on one screen, drawn after real library objects: a card-catalogue drawer for the books, a book pocket for lending, a date-due slip for the loans, library cards for the members and a catalogue terminal for the log; light and night versions, usable on a phone
- Web interface with a JSON API, served by the JDK's built-in `HttpServer` (no external library)
- Data is saved to `library-data.txt` after every change and loaded on the next run
- Support multiple book types with distinct borrowing rules:
  - **Printed Book** — a set number of physical copies, 14-day loan period
  - **E-book** — unlimited copies, 7-day loan period

## Project Structure

```text
Java-Library-Management/
├── src/
│   ├── main/
│   │   ├── Main.java
│   │   ├── model/
│   │   │   ├── Book.java
│   │   │   ├── PrintedBook.java
│   │   │   ├── Ebook.java
│   │   │   ├── Borrowable.java
│   │   │   ├── User.java
│   │   │   ├── BorrowRecord.java
│   │   │   └── Reservation.java
│   │   ├── service/
│   │   │   ├── Library.java
│   │   │   └── LibraryStorage.java   # Saves and loads library-data.txt
│   │   └── web/
│   │       ├── WebServer.java        # Page and API on localhost
│   │       └── Json.java
│   └── test/
│       ├── LibraryTest.java          # Tests, no external library
│       └── WebServerTest.java        # Calls the API over HTTP
├── docs/
│   ├── index.html        # Web page: uses the API, or runs alone on GitHub Pages
│   └── screenshot.png    # Picture in this README
├── README.md
└── .gitignore
```

## Technologies

- Java 17+
- Java Collections (`List`, `ArrayList`)
- `java.time.LocalDate`
- Java Stream API
- Command-line interface (`Scanner`)
- `com.sun.net.httpserver.HttpServer` for the web interface

## Getting Started

### Requirements

- JDK 17 or later
- Any Java IDE (IntelliJ IDEA, Eclipse, VS Code) — optional

### Compile and run from the command line

```bash
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out main.Main
java -cp out test.LibraryTest     # run the tests
java -cp out test.WebServerTest
```

On Windows PowerShell:

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem src -Recurse -Filter *.java).FullName
java -cp out main.Main
```

### Run the web interface

```bash
java -cp out main.Main --web        # or: --web 9000
```

Then open <http://localhost:8080>. The page and the console menu share `library-data.txt`, so run one at a time. The server only listens on this computer, because the API has no login.

| Request | Fields |
|---|---|
| `GET /api/state` | |
| `POST /api/borrow`, `return`, `renew`, `reserve`, `cancel` | `user`, `book` |
| `POST /api/addBook` | `type` (`printed` or `ebook`), `id`, `title`, `author`, `shelf`, `copies`, `link` |
| `POST /api/removeBook` | `id` |
| `POST /api/addUser` | `id`, `name` |

Fields are form-encoded and every `POST` needs the header `X-Library: 1`, so other websites cannot send commands. The reply is `{ok, messages, state}`.

### Or run from an IDE

Open the project and run `src/main/Main.java` directly.

## Usage

On launch, the program presents a menu-driven interface:

```text
===== LIBRARY MANAGEMENT =====
1. Add book
2. Remove book
3. Search book
4. Show all books
5. Add user
6. Show users
7. Borrow book
8. Return book
9. Show overdue books
10. Renew book
11. Reserve book
12. Cancel reservation
13. Borrowing history and suggestions
14. Report
0. Exit
```

## Learning Goals

This project was built to practice:

- Class and object design
- Encapsulation, inheritance, abstraction, and polymorphism
- Interface design and the Interface Segregation Principle
- Modeling relationships between objects (composition)
- Organizing a project into `model`/`service` layers
- Working with Java Collections and the Stream API

## Possible Improvements

- Store data in a database

