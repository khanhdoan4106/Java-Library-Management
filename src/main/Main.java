package main;

import main.model.Book;
import main.model.BorrowRecord;
import main.model.Ebook;
import main.model.PrintedBook;
import main.model.Reservation;
import main.model.User;
import main.service.Library;
import main.service.LibraryStorage;
import main.web.WebServer;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.Scanner;

public class Main {
    private static Library library = new Library();
    private static Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);
    private static LibraryStorage storage = new LibraryStorage(Path.of("library-data.txt"));

    // Người dùng đóng luồng nhập (Ctrl+Z, Ctrl+D) hoặc input từ tệp đã hết
    private static class EndOfInput extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    public static void main(String[] args) {
        useUtf8Console();
        if (storage.exists()) {
            try {
                storage.load(library);
            } catch (IOException e) {
                // Dừng lại để không ghi đè lên dữ liệu cũ
                System.out.println("Không đọc được dữ liệu đã lưu: " + e.getMessage());
                System.out.println("Hãy sửa hoặc đổi tên tệp đó rồi chạy lại.");
                return;
            }
        } else {
            seedData(); // vài dữ liệu mẫu cho lần chạy đầu
        }

        if (args.length > 0 && args[0].equals("--web")) {
            runWeb(args);
            return;
        }

        try {
            runMenu();
        } catch (EndOfInput e) {
            System.out.println();
        }
        System.out.println("Tạm biệt!");
    }

    // java -cp out main.Main --web [cổng]
    private static void runWeb(String[] args) {
        int port;
        try {
            port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
            port = new WebServer(library, storage, Path.of("docs", "index.html")).start(port);
        } catch (IllegalArgumentException e) {
            System.out.println("Cổng không hợp lệ: " + args[1]);
            return;
        } catch (IOException e) {
            System.out.println("Không mở được cổng, có thể chương trình khác đang dùng: " + e.getMessage());
            return;
        }
        System.out.println("Mở http://localhost:" + port + " trong trình duyệt. Bấm Ctrl+C để dừng.");
    }

    // Console Windows mặc định không dùng UTF-8 nên tiếng Việt bị vỡ chữ
    private static void useUtf8Console() {
        if (System.getProperty("os.name").startsWith("Windows")) {
            try {
                new ProcessBuilder("cmd", "/c", "chcp 65001 > nul").inheritIO().start().waitFor();
            } catch (IOException e) {
                // Không đổi được bảng mã thì vẫn chạy tiếp, chỉ là chữ có dấu hiển thị xấu
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
    }

    private static void save() {
        try {
            storage.save(library);
        } catch (IOException e) {
            System.out.println("Không lưu được dữ liệu: " + e.getMessage());
        }
    }

    private static void runMenu() {
        boolean running = true;
        while (running) {
            library.refreshHolds();
            printMenu();
            int choice = readInt("Chọn: ", 0, 14);
            switch (choice) {
                case 1 -> addBook();
                case 2 -> removeBook();
                case 3 -> searchBook();
                case 4 -> library.printAllBooks();
                case 5 -> addUser();
                case 6 -> showUsers();
                case 7 -> withUserAndBook(library::borrowBook);
                case 8 -> withUserAndBook(library::returnBook);
                case 9 -> library.printOverdueRecords();
                case 10 -> withUserAndBook(library::renewBook);
                case 11 -> withUserAndBook(library::reserveBook);
                case 12 -> withUserAndBook(library::cancelReservation);
                case 13 -> showHistory();
                case 14 -> library.printReport();
                case 0 -> running = false;
            }
            if (List.of(1, 2, 5, 7, 8, 10, 11, 12).contains(choice)) save();
            System.out.println();
        }
    }

    private static void printMenu() {
        System.out.println("===== LIBRARY MANAGEMENT =====");
        System.out.println("1. Add book");
        System.out.println("2. Remove book");
        System.out.println("3. Search book");
        System.out.println("4. Show all books");
        System.out.println("5. Add user");
        System.out.println("6. Show users");
        System.out.println("7. Borrow book");
        System.out.println("8. Return book");
        System.out.println("9. Show overdue books");
        System.out.println("10. Renew book");
        System.out.println("11. Reserve book");
        System.out.println("12. Cancel reservation");
        System.out.println("13. Borrowing history and suggestions");
        System.out.println("14. Report");
        System.out.println("0. Exit");
    }

    private static void addBook() {
        int type = readInt("Loại sách (1-Printed / 2-Ebook): ", 1, 2);
        String id = readText("ID: ");
        String title = readText("Tên sách: ");
        String author = readText("Tác giả: ");

        if (type == 1) {
            int shelf = readInt("Số kệ: ", 0, 9999);
            int copies = readInt("Số bản: ", 1, 9999);
            if (library.addBook(new PrintedBook(id, title, author, shelf, copies))) {
                System.out.println("Đã thêm sách.");
            }
        } else {
            String link = readText("Link tải: ");
            if (library.addBook(new Ebook(id, title, author, link))) {
                System.out.println("Đã thêm sách.");
            }
        }
    }

    private static void removeBook() {
        String id = readText("Nhập ID sách cần xóa: ");
        Book book = library.findBookById(id);
        if (book == null) {
            System.out.println("Không tìm thấy sách.");
            return;
        }
        if (library.removeBook(book)) {
            System.out.println("Đã xóa sách.");
        }
    }

    private static void searchBook() {
        String keyword = readText("Tên sách hoặc tác giả: ");
        List<Book> results = library.search(keyword);
        if (results.isEmpty()) {
            System.out.println("Không tìm thấy sách nào.");
        } else {
            results.forEach(b -> System.out.println(b.getInfo()));
        }
    }

    private static void addUser() {
        String id = readText("ID: ");
        String name = readText("Tên: ");
        if (library.addUser(new User(id, name))) {
            System.out.println("Đã thêm user.");
        }
    }

    private static void showUsers() {
        if (library.getUsers().isEmpty()) System.out.println("Chưa có user nào.");
        for (User u : library.getUsers()) {
            System.out.println(u.getId() + " - " + u.getName()
                    + " (đang mượn: " + u.getCurrentlyBorrowedCount() + ")");
            for (BorrowRecord r : u.getBorrowHistory()) {
                if (r.isOpen()) System.out.println("    " + r.getBook().getTitle() + ", hạn trả " + r.getDueDate());
            }
            for (Reservation r : library.getReservations()) {
                if (r.getUser().equals(u)) System.out.println("    " + r.getBook().getTitle()
                        + (r.isReady() ? ", đang giữ tới " + r.getHoldUntil() : ", đang chờ"));
            }
        }
    }

    private static void showHistory() {
        User user = library.findUserById(readText("ID user: "));
        if (user == null) {
            System.out.println("Không tìm thấy user.");
            return;
        }
        if (user.getBorrowHistory().isEmpty()) System.out.println("Chưa mượn cuốn nào.");
        for (BorrowRecord r : user.getBorrowHistory()) {
            System.out.println("  " + r.getBorrowDate() + "  " + r.getBook().getTitle() + "  "
                    + (r.isOpen() ? "hạn trả " + r.getDueDate() : "đã trả " + r.getReturnDate())
                    + (r.getRenewals() > 0 ? ", gia hạn " + r.getRenewals() + " lần" : "")
                    + (library.getFine(r) > 0 ? ", phạt " + Library.money(library.getFine(r)) : ""));
        }
        var suggestions = library.suggest(user, 3);
        if (!suggestions.isEmpty()) {
            System.out.println("Người đọc giống " + user.getName() + " còn mượn:");
            suggestions.keySet().forEach(b -> System.out.println("  " + b.getInfo()));
        }
    }

    private static void withUserAndBook(BiPredicate<User, Book> action) {
        User user = library.findUserById(readText("ID user: "));
        Book book = library.findBookById(readText("ID sách: "));
        if (user == null || book == null) {
            System.out.println("Không tìm thấy user hoặc sách.");
            return;
        }
        action.test(user, book);
    }

    // Hỏi lại tới khi có nội dung
    private static String readText(String prompt) {
        while (true) {
            System.out.print(prompt);
            if (!scanner.hasNextLine()) throw new EndOfInput();
            String line = scanner.nextLine().trim();
            if (!line.isEmpty()) return line;
            System.out.println("Không được để trống.");
        }
    }

    private static int readInt(String prompt, int min, int max) {
        while (true) {
            try {
                int value = Integer.parseInt(readText(prompt));
                if (value >= min && value <= max) return value;
            } catch (NumberFormatException e) {
                // rơi xuống thông báo bên dưới
            }
            System.out.println("Vui lòng nhập số từ " + min + " đến " + max + ".");
        }
    }

    private static void seedData() {
        library.addBook(new PrintedBook("B001", "Clean Code", "Robert C. Martin", 12, 2));
        library.addBook(new Ebook("B002", "Effective Java", "Joshua Bloch", "https://example.com/effective-java"));
        library.addUser(new User("U001", "Nguyễn Văn A"));
    }
}
