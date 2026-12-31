package test;

import main.model.Book;
import main.model.Ebook;
import main.model.PrintedBook;
import main.model.User;
import main.service.Library;
import main.service.LibraryStorage;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Test không cần thư viện ngoài. Chạy: java -cp out test.LibraryTest */
public class LibraryTest {
    private static int passed = 0;
    private static int failed = 0;
    private static LocalDate today;
    private static Library lib;
    private static User an;
    private static User binh;
    private static PrintedBook clean;
    private static Ebook java;

    public static void main(String[] args) throws IOException {
        PrintStream console = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream())); // ẩn thông báo của Library

        reset();
        check("mượn sách giấy", lib.borrowBook(an, clean));
        check("không mượn trùng sách giấy", !lib.borrowBook(an, clean));
        check("còn bản thứ hai cho người khác", lib.borrowBook(binh, clean));
        check("hết bản", !clean.isAvailable() && clean.getAvailableCopies() == 0);
        check("không xoá sách đang cho mượn", !lib.removeBook(clean));
        check("trả sách", lib.returnBook(an, clean) && clean.getAvailableCopies() == 1);
        check("không trả hai lần", !lib.returnBook(an, clean));
        check("mượn lại sau khi trả", lib.borrowBook(an, clean));

        reset();
        check("mượn ebook", lib.borrowBook(an, java));
        check("không mượn trùng ebook", !lib.borrowBook(an, java));
        check("ebook không giới hạn số người", lib.borrowBook(binh, java));

        reset();
        for (int i = 1; i <= Library.MAX_BOOKS_PER_USER; i++) {
            Ebook e = new Ebook("X" + i, "Sách " + i, "TG", "link");
            lib.addBook(e);
            check("mượn cuốn thứ " + i, lib.borrowBook(an, e));
        }
        check("quá giới hạn mỗi người", !lib.borrowBook(an, clean) && clean.getAvailableCopies() == 2);

        reset();
        lib.borrowBook(an, clean);
        today = today.plusDays(14);
        check("đúng ngày hẹn chưa quá hạn", !lib.getRecords().get(0).isOverdue(today));
        today = today.plusDays(3);
        check("trễ 3 ngày", lib.getRecords().get(0).getLateDays(today) == 3);
        lib.returnBook(an, clean);
        today = today.plusDays(100);
        check("tiền phạt dừng ở ngày trả", lib.getFine(lib.getRecords().get(0)) == 3 * Library.FINE_PER_DAY);
        check("định dạng tiền", Library.money(28_000).equals("28.000đ"));

        reset();
        check("trùng ID không phân biệt hoa thường", !lib.addBook(new Ebook("b001", "Khác", "TG", "")));
        lib.addBook(new Ebook("B9", "Lập trình Đa luồng", "Đỗ Ánh", ""));
        check("tìm không dấu", lib.search("lap trinh da").size() == 1);
        check("tìm theo tác giả", lib.search("ĐỖ ánh").size() == 1);
        check("không thấy", lib.search("zzz").isEmpty());

        User chi = new User("U3", "Chi");
        reset();
        lib.addUser(chi);
        lib.borrowBook(an, clean);
        check("còn bản thì không cần đặt trước", !lib.reserveBook(chi, clean));
        check("ebook không cần đặt trước", !lib.reserveBook(chi, java));
        lib.borrowBook(binh, clean);
        check("đang mượn thì không đặt trước", !lib.reserveBook(an, clean));
        check("hết bản thì đặt được", lib.reserveBook(chi, clean) && !lib.reserveBook(chi, clean));
        check("có người chờ thì không gia hạn", !lib.renewBook(an, clean));
        lib.returnBook(an, clean);
        check("trả sách thì giữ cho người chờ", lib.queueOf(clean).get(0).isReady());
        check("người khác không lấy được bản đang giữ", !lib.borrowBook(an, clean));
        check("người khác xếp hàng sau", lib.reserveBook(an, clean) && !lib.queueOf(clean).get(1).isReady());
        today = today.plusDays(Library.HOLD_DAYS);
        lib.refreshHolds();
        check("ngày giữ cuối vẫn còn", lib.queueOf(clean).get(0).getUser() == chi);
        today = today.plusDays(1);
        lib.refreshHolds();
        check("quá ngày giữ thì tới người kế tiếp", lib.queueOf(clean).size() == 1 && lib.queueOf(clean).get(0).getUser() == an
                && lib.queueOf(clean).get(0).isReady());
        check("người được giữ mượn được, hết lượt chờ", lib.borrowBook(an, clean) && lib.queueOf(clean).isEmpty());
        lib.reserveBook(chi, clean);
        check("huỷ đặt trước", lib.cancelReservation(chi, clean) && !lib.cancelReservation(chi, clean));

        reset();
        lib.borrowBook(an, clean);
        LocalDate due = lib.getRecords().get(0).getDueDate();
        check("gia hạn thêm 14 ngày", lib.renewBook(an, clean) && lib.getRecords().get(0).getDueDate().equals(due.plusDays(14)));
        check("gia hạn tối đa 2 lần", lib.renewBook(an, clean) && !lib.renewBook(an, clean));
        lib.borrowBook(binh, clean);
        today = today.plusDays(15);
        check("quá hạn thì không gia hạn", !lib.renewBook(binh, clean));

        reset();
        lib.addUser(chi);
        Ebook third = new Ebook("B3", "Refactoring", "Martin Fowler", "");
        lib.addBook(third);
        lib.borrowBook(an, clean);
        lib.borrowBook(binh, clean);
        lib.borrowBook(binh, java);
        lib.borrowBook(chi, third);
        check("gợi ý sách của người đọc giống mình", List.copyOf(lib.suggest(an, 5).keySet()).equals(List.of(java)));
        check("không gợi ý khi không có sách chung", lib.suggest(chi, 5).isEmpty());
        check("sách mượn nhiều nhất", lib.topBooks(1).equals(Map.of(clean, 2L)));
        check("chưa ai trả thì chưa có tỉ lệ", lib.getOnTimePercent() == -1);
        lib.returnBook(an, clean);
        today = today.plusDays(16);
        lib.returnBook(binh, clean);
        check("tỉ lệ trả đúng hạn", lib.getOnTimePercent() == 50);
        // Clean Code trễ 2 ngày, hai ebook chưa trả trễ 9 ngày mỗi cuốn
        check("tổng tiền phạt", lib.getTotalFines() == (2 + 9 + 9) * Library.FINE_PER_DAY);

        reset();
        lib.addBook(new Ebook("B9", "Tên có\ttab và \\n gạch", "Tác giả", "l"));
        lib.borrowBook(an, clean);
        lib.borrowBook(an, java);
        lib.returnBook(an, java);
        lib.removeBook(java);
        lib.renewBook(an, clean);
        lib.borrowBook(binh, clean);
        lib.addUser(chi);
        lib.reserveBook(chi, clean);
        Path file = Files.createTempFile("library", ".txt");
        try {
            LibraryStorage storage = new LibraryStorage(file);
            storage.save(lib);
            Library again = new Library(() -> today);
            storage.load(again);
            Book b9 = again.findBookById("B9");
            check("lưu rồi đọc lại giữ ký tự đặc biệt", b9.getTitle().equals("Tên có\ttab và \\n gạch"));
            check("đọc lại số bản còn", ((PrintedBook) again.findBookById("B001")).getAvailableCopies() == 0);
            check("đọc lại số sách đang mượn", again.findUserById("U1").getCurrentlyBorrowedCount() == 1);
            check("lịch sử giữ tên sách đã xoá", again.getRecords().get(1).getBook().getTitle().equals("Effective Java"));
            check("đọc lại số lần gia hạn", again.getRecords().get(0).getRenewals() == 1);
            check("đọc lại hàng chờ", again.getReservations().size() == 1 && !again.getReservations().get(0).isReady());
            storage.save(again);
            check("lưu lại không đổi gì", again.getReservations().get(0).getUser().getName().equals("Chi"));
            Files.writeString(file, "PRINTED\tB1\tS\tT\t1\t1\nUSER\tU1\tAn\nRECORD\tU1\tB1\t2026-01-01\t2026-01-15\t\tS\tT\n");
            Library old = new Library(() -> today);
            storage.load(old);
            check("đọc được tệp của bản cũ", old.getRecords().get(0).getRenewals() == 0);
            Files.writeString(file, "PRINTED\tB1\tthiếu cột\n");
            boolean reported = false;
            try {
                storage.load(new Library());
            } catch (IOException e) {
                reported = e.getMessage().contains("dòng 1");
            }
            check("tệp hỏng thì báo dòng lỗi", reported);
        } finally {
            Files.delete(file);
        }

        System.setOut(console);
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void reset() {
        today = LocalDate.of(2026, 1, 1);
        lib = new Library(() -> today);
        an = new User("U1", "An");
        binh = new User("U2", "Bình");
        clean = new PrintedBook("B001", "Clean Code", "Robert C. Martin", 12, 2);
        java = new Ebook("B002", "Effective Java", "Joshua Bloch", "link");
        lib.addUser(an);
        lib.addUser(binh);
        lib.addBook(clean);
        lib.addBook(java);
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.err.println("FAIL: " + name);
        }
    }
}
