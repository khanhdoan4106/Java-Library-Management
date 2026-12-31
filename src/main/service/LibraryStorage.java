package main.service;

import main.model.Book;
import main.model.BorrowRecord;
import main.model.Ebook;
import main.model.PrintedBook;
import main.model.Reservation;
import main.model.User;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Lưu thư viện vào một tệp văn bản UTF-8, mỗi dòng một đối tượng, các cột cách nhau bằng tab:
 *   PRINTED  id  tên  tác giả  số kệ  số bản
 *   EBOOK    id  tên  tác giả  link
 *   USER     id  tên
 *   RECORD   id user  id sách  ngày mượn  hạn trả  ngày trả (trống nếu chưa trả)  tên sách  tác giả  số lần gia hạn
 *   HOLD     id user  id sách  ngày đặt  giữ tới ngày (trống nếu còn chờ)
 */
public class LibraryStorage {
    private final Path file;

    public LibraryStorage(Path file) {
        this.file = file;
    }

    public boolean exists() {
        return Files.exists(file);
    }

    // Ghi ra tệp tạm rồi mới thay tệp cũ, để tắt máy giữa chừng cũng không mất dữ liệu
    public void save(Library library) throws IOException {
        List<String> lines = new ArrayList<>();
        for (Book b : library.getBooks()) {
            if (b instanceof PrintedBook p) {
                lines.add(row("PRINTED", p.getId(), p.getTitle(), p.getAuthor(), p.getShelfNumber(), p.getTotalCopies()));
            } else if (b instanceof Ebook e) {
                lines.add(row("EBOOK", e.getId(), e.getTitle(), e.getAuthor(), e.getDownloadLink()));
            }
        }
        for (User u : library.getUsers()) lines.add(row("USER", u.getId(), u.getName()));
        for (BorrowRecord r : library.getRecords()) {
            lines.add(row("RECORD", r.getUser().getId(), r.getBook().getId(), r.getBorrowDate(), r.getDueDate(),
                    r.getReturnDate() == null ? "" : r.getReturnDate(), r.getBook().getTitle(), r.getBook().getAuthor(),
                    r.getRenewals()));
        }
        for (Reservation r : library.getReservations()) {
            lines.add(row("HOLD", r.getUser().getId(), r.getBook().getId(), r.getReservedDate(),
                    r.isReady() ? r.getHoldUntil() : ""));
        }
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, lines, StandardCharsets.UTF_8);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    // Nạp vào một thư viện rỗng. Tệp hỏng thì báo số dòng thay vì âm thầm bỏ qua.
    public void load(Library library) throws IOException {
        int number = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            number++;
            if (line.isBlank()) continue;
            try {
                loadLine(library, line.split("\t", -1));
            } catch (RuntimeException e) {
                throw new IOException("dòng " + number + " của " + file + " không hợp lệ", e);
            }
        }
    }

    private void loadLine(Library library, String[] c) {
        for (int i = 0; i < c.length; i++) c[i] = unescape(c[i]);
        switch (c[0]) {
            case "PRINTED" -> library.addBook(
                    new PrintedBook(c[1], c[2], c[3], Integer.parseInt(c[4]), Integer.parseInt(c[5])));
            case "EBOOK" -> library.addBook(new Ebook(c[1], c[2], c[3], c[4]));
            case "USER" -> library.addUser(new User(c[1], c[2]));
            case "RECORD" -> {
                User user = library.findUserById(c[1]);
                Book book = library.findBookById(c[2]);
                LocalDate returned = c[5].isEmpty() ? null : LocalDate.parse(c[5]);
                if (user == null || (book == null && returned == null)) throw new IllegalArgumentException();
                // Sách đã xoá sau khi trả: giữ tên trong lịch sử mượn
                if (book == null) book = new Ebook(c[2], c[6], c[7], "");
                library.restoreRecord(new BorrowRecord(user, book, LocalDate.parse(c[3]), LocalDate.parse(c[4]), returned,
                        c.length > 8 ? Integer.parseInt(c[8]) : 0)); // tệp cũ chưa có cột này
            }
            case "HOLD" -> {
                User user = library.findUserById(c[1]);
                Book book = library.findBookById(c[2]);
                if (user == null || book == null) throw new IllegalArgumentException();
                library.restoreReservation(new Reservation(user, book, LocalDate.parse(c[3]),
                        c[4].isEmpty() ? null : LocalDate.parse(c[4])));
            }
            default -> throw new IllegalArgumentException();
        }
    }

    private static String row(Object... columns) {
        List<String> out = new ArrayList<>();
        for (Object c : columns) out.add(escape(String.valueOf(c)));
        return String.join("\t", out);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch != '\\' || i + 1 == s.length()) {
                out.append(ch);
                continue;
            }
            char next = s.charAt(++i);
            out.append(next == 't' ? '\t' : next == 'n' ? '\n' : next == 'r' ? '\r' : next);
        }
        return out.toString();
    }
}
