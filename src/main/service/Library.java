package main.service;

import main.model.Book;
import main.model.Borrowable;
import main.model.BorrowRecord;
import main.model.Reservation;
import main.model.User;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class Library {
    public static final int MAX_BOOKS_PER_USER = 5;
    public static final long FINE_PER_DAY = 2_000; // đồng, cho mỗi ngày trễ
    public static final int MAX_RENEWALS = 2;
    public static final int HOLD_DAYS = 3; // giữ sách cho người đặt trước trong mấy ngày

    private List<Book> books;
    private List<User> users;
    private List<BorrowRecord> records;
    private List<Reservation> reservations; // theo thứ tự đặt

    private Consumer<String> out = message -> System.out.println(message); // nơi nhận thông báo
    private final Supplier<LocalDate> today; // thay được khi test, để không phải chờ 14 ngày

    public Library() {
        this(LocalDate::now);
    }

    public Library(Supplier<LocalDate> today) {
        this.today = today;
        this.books = new ArrayList<>();
        this.users = new ArrayList<>();
        this.records = new ArrayList<>();
        this.reservations = new ArrayList<>();
    }

    // Giao diện web nhận thông báo để gửi về trình duyệt thay vì in ra console
    public void setOutput(Consumer<String> out) {
        this.out = out;
    }

    public LocalDate getToday() {
        return today.get();
    }

    public boolean addBook(Book book) {
        if (findBookById(book.getId()) != null) {
            out.accept("ID sách '" + book.getId() + "' đã tồn tại.");
            return false;
        }
        books.add(book);
        return true;
    }

    public boolean addUser(User user) {
        if (findUserById(user.getId()) != null) {
            out.accept("ID user '" + user.getId() + "' đã tồn tại.");
            return false;
        }
        users.add(user);
        return true;
    }

    public List<Book> getBooks() {
        return Collections.unmodifiableList(books);
    }

    public List<User> getUsers() {
        return Collections.unmodifiableList(users);
    }

    public List<BorrowRecord> getRecords() {
        return Collections.unmodifiableList(records);
    }

    public boolean removeBook(Book book) {
        boolean currentlyBorrowed = records.stream()
                .anyMatch(r -> r.getBook().equals(book) && r.isOpen());
        if (currentlyBorrowed) {
            out.accept("Không thể xóa '" + book.getTitle() + "' vì đang được mượn.");
            return false;
        }
        reservations.removeIf(r -> r.getBook().equals(book));
        return books.remove(book);
    }

    public Book findBookById(String id) {
        for (Book b : books) {
            if (b.getId().equalsIgnoreCase(id)) return b;
        }
        return null;
    }

    public User findUserById(String id) {
        for (User u : users) {
            if (u.getId().equalsIgnoreCase(id)) return u;
        }
        return null;
    }

    public boolean borrowBook(User user, Book book) {
        if (findOpenRecord(user, book) != null) {
            out.accept(user.getName() + " đang mượn '" + book.getTitle() + "' rồi.");
            return false;
        }
        if (user.getCurrentlyBorrowedCount() >= MAX_BOOKS_PER_USER) {
            out.accept(user.getName() + " đã mượn đủ " + MAX_BOOKS_PER_USER + " cuốn, cần trả bớt trước.");
            return false;
        }
        if (book instanceof Borrowable b) {
            refreshHolds();
            if (!b.isAvailable()) {
                out.accept("'" + book.getTitle() + "' hiện không có sẵn để mượn, có thể đặt trước.");
                return false;
            }
            long heldForOthers = queueOf(book).stream()
                    .filter(r -> r.isReady() && !r.getUser().equals(user)).count();
            if (b.getAvailableCopies() <= heldForOthers) {
                out.accept("'" + book.getTitle() + "' đang được giữ cho người đặt trước.");
                return false;
            }
            b.takeCopy();
            reservations.remove(findReservation(user, book));
        }
        BorrowRecord record = new BorrowRecord(user, book, today.get());
        user.addRecord(record);
        records.add(record);
        out.accept(user.getName() + " đã mượn '" + book.getTitle() + "', hạn trả: " + record.getDueDate());
        return true;
    }

    public boolean returnBook(User user, Book book) {
        BorrowRecord record = findOpenRecord(user, book);
        if (record == null) {
            out.accept(user.getName() + " không có bản ghi mượn sách này.");
            return false;
        }
        record.markReturned(today.get());
        if (book instanceof Borrowable b) b.returnCopy();
        long lateDays = record.getLateDays(today.get());
        out.accept(user.getName() + " đã trả '" + book.getTitle() + "'"
                + (lateDays > 0 ? " (TRỄ " + lateDays + " NGÀY, phạt " + money(getFine(record)) + ")" : " (đúng hạn)"));
        refreshHolds();
        return true;
    }

    // Gia hạn thêm một lượt mượn, trừ khi đã trễ, hết lượt hoặc có người đang chờ cuốn này
    public boolean renewBook(User user, Book book) {
        BorrowRecord record = findOpenRecord(user, book);
        if (record == null) {
            out.accept(user.getName() + " không có bản ghi mượn sách này.");
            return false;
        }
        if (record.isOverdue(today.get())) {
            out.accept("'" + book.getTitle() + "' đã quá hạn, cần trả trước.");
            return false;
        }
        if (record.getRenewals() >= MAX_RENEWALS) {
            out.accept("'" + book.getTitle() + "' đã gia hạn đủ " + MAX_RENEWALS + " lần.");
            return false;
        }
        if (queueOf(book).stream().anyMatch(r -> !r.isReady())) {
            out.accept("Không gia hạn được: có người đang chờ '" + book.getTitle() + "'.");
            return false;
        }
        record.renew();
        out.accept(user.getName() + " đã gia hạn '" + book.getTitle() + "', hạn trả mới: " + record.getDueDate());
        return true;
    }

    // Đặt trước sách giấy khi không còn bản nào mượn được ngay
    public boolean reserveBook(User user, Book book) {
        refreshHolds();
        List<Reservation> queue = queueOf(book);
        if (!(book instanceof Borrowable b) || b.getAvailableCopies() > queue.size()) {
            out.accept("'" + book.getTitle() + "' đang có sẵn, mượn được ngay.");
            return false;
        }
        if (findOpenRecord(user, book) != null) {
            out.accept(user.getName() + " đang mượn '" + book.getTitle() + "' rồi.");
            return false;
        }
        if (findReservation(user, book) != null) {
            out.accept(user.getName() + " đã đặt trước '" + book.getTitle() + "' rồi.");
            return false;
        }
        reservations.add(new Reservation(user, book, today.get(), null));
        out.accept(user.getName() + " đã đặt trước '" + book.getTitle() + "', đứng thứ " + (queue.size() + 1) + " trong hàng chờ.");
        return true;
    }

    public boolean cancelReservation(User user, Book book) {
        if (!reservations.remove(findReservation(user, book))) {
            out.accept(user.getName() + " không đặt trước sách này.");
            return false;
        }
        out.accept(user.getName() + " đã huỷ đặt trước '" + book.getTitle() + "'.");
        refreshHolds();
        return true;
    }

    // Bỏ các lượt giữ đã hết hạn, rồi giữ bản còn trống cho người đứng đầu hàng chờ
    public void refreshHolds() {
        for (Reservation r : List.copyOf(reservations)) {
            if (r.isReady() && r.getHoldUntil().isBefore(today.get())) {
                reservations.remove(r);
                out.accept(r.getUser().getName() + " không đến lấy '" + r.getBook().getTitle() + "', lượt đặt trước đã huỷ.");
            }
        }
        for (Reservation r : reservations) {
            long held = queueOf(r.getBook()).stream().filter(Reservation::isReady).count();
            if (!r.isReady() && ((Borrowable) r.getBook()).getAvailableCopies() > held) {
                r.hold(today.get().plusDays(HOLD_DAYS));
                out.accept("Giữ '" + r.getBook().getTitle() + "' cho " + r.getUser().getName() + " tới " + r.getHoldUntil() + ".");
            }
        }
    }

    public List<Reservation> getReservations() {
        return Collections.unmodifiableList(reservations);
    }

    public List<Reservation> queueOf(Book book) {
        return reservations.stream().filter(r -> r.getBook().equals(book)).toList();
    }

    private Reservation findReservation(User user, Book book) {
        return queueOf(book).stream().filter(r -> r.getUser().equals(user)).findFirst().orElse(null);
    }

    void restoreReservation(Reservation reservation) {
        if (!(reservation.getBook() instanceof Borrowable)) throw new IllegalArgumentException();
        reservations.add(reservation);
    }

    // Thêm lại bản ghi đọc từ tệp; sách và user phải có sẵn trong thư viện
    void restoreRecord(BorrowRecord record) {
        if (record.isOpen() && record.getBook() instanceof Borrowable b) b.takeCopy();
        record.getUser().addRecord(record);
        records.add(record);
    }

    private BorrowRecord findOpenRecord(User user, Book book) {
        for (BorrowRecord r : records) {
            if (r.isOpen() && r.getUser().equals(user) && r.getBook().equals(book)) return r;
        }
        return null;
    }

    public long getFine(BorrowRecord record) {
        return record.getLateDays(today.get()) * FINE_PER_DAY;
    }

    public static String money(long amount) {
        return String.format(Locale.GERMANY, "%,dđ", amount); // 28.000đ
    }

    // Tìm theo tên sách hoặc tác giả, không phân biệt hoa thường và dấu: "lap trinh" thấy "Lập trình"
    public List<Book> search(String keyword) {
        String key = plain(keyword);
        List<Book> result = new ArrayList<>();
        for (Book b : books) {
            if (plain(b.getTitle()).contains(key) || plain(b.getAuthor()).contains(key)) {
                result.add(b);
            }
        }
        return result;
    }

    // Sách được mượn nhiều nhất, kèm số lượt
    public Map<Book, Long> topBooks(int limit) {
        return ranked(records.stream().collect(Collectors.groupingBy(
                BorrowRecord::getBook, LinkedHashMap::new, Collectors.counting())), limit);
    }

    /**
     * Gợi ý sách cho một người: người nào từng mượn chung sách với họ thì những cuốn khác
     * người đó mượn được cộng điểm bằng số cuốn chung.
     */
    public Map<Book, Long> suggest(User user, int limit) {
        List<Book> mine = booksOf(user);
        Map<Book, Long> score = new LinkedHashMap<>();
        for (User other : users) {
            List<Book> theirs = booksOf(other);
            long shared = theirs.stream().filter(mine::contains).count();
            if (other.equals(user) || shared == 0) continue;
            for (Book b : theirs) {
                if (!mine.contains(b) && books.contains(b)) score.merge(b, shared, Long::sum);
            }
        }
        return ranked(score, limit);
    }

    private static List<Book> booksOf(User user) {
        return user.getBorrowHistory().stream().map(BorrowRecord::getBook).distinct().toList();
    }

    private static Map<Book, Long> ranked(Map<Book, Long> counts, int limit) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    // Tiền phạt của mọi lượt mượn, kể cả sách chưa trả
    public long getTotalFines() {
        return records.stream().mapToLong(this::getFine).sum();
    }

    // Phần trăm lượt đã trả mà trả đúng hạn; -1 nếu chưa ai trả sách
    public int getOnTimePercent() {
        List<BorrowRecord> returned = records.stream().filter(r -> !r.isOpen()).toList();
        if (returned.isEmpty()) return -1;
        long onTime = returned.stream().filter(r -> !r.isOverdue(today.get())).count();
        return (int) Math.round(100.0 * onTime / returned.size());
    }

    public void printReport() {
        System.out.println("Lượt mượn: " + records.size() + ", đang mượn: " + records.stream().filter(BorrowRecord::isOpen).count()
                + ", đang chờ: " + reservations.size());
        if (getOnTimePercent() >= 0) System.out.println("Trả đúng hạn: " + getOnTimePercent() + "%");
        System.out.println("Tổng tiền phạt: " + money(getTotalFines()));
        System.out.println("Mượn nhiều nhất:");
        topBooks(5).forEach((book, n) -> System.out.printf("  %-30s %s %d%n", book.getTitle(), "#".repeat((int) Math.min(n, 40)), n));
    }

    private static String plain(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replace('đ', 'd');
    }

    public void printAllBooks() {
        if (books.isEmpty()) System.out.println("Chưa có sách nào.");
        for (Book b : books) {
            int waiting = queueOf(b).size();
            System.out.println(b.getInfo() + (waiting > 0 ? " | Đặt trước: " + waiting : ""));
        }
    }

    public void printOverdueRecords() {
        boolean found = false;
        for (BorrowRecord r : records) {
            if (r.isOpen() && r.isOverdue(today.get())) {
                System.out.println("QUÁ HẠN " + r.getLateDays(today.get()) + " ngày, phạt " + money(getFine(r)) + ": " + r);
                found = true;
            }
        }
        if (!found) System.out.println("Không có sách nào quá hạn.");
    }
}
