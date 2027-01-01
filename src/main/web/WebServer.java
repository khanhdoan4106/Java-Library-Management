package main.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import main.model.Book;
import main.model.Ebook;
import main.model.PrintedBook;
import main.model.User;
import main.service.Library;
import main.service.LibraryStorage;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * Trang web và API cho thư viện, dùng HttpServer có sẵn trong JDK.
 *   GET  /            trang docs/index.html
 *   GET  /api/state   toàn bộ dữ liệu
 *   POST /api/borrow, return, renew, reserve, cancel   user, book
 *   POST /api/addBook     type (printed, ebook), id, title, author, shelf, copies, link
 *   POST /api/removeBook  id
 *   POST /api/addUser     id, name
 * Mỗi lệnh POST trả về {ok, messages, state}. HttpServer chạy lần lượt từng yêu cầu trên một luồng,
 * nên Library không cần khoá.
 */
public class WebServer {
    private static final int MAX_BODY = 10_000;

    private final Library library;
    private final LibraryStorage storage;
    private final Path page;
    private final List<String> messages = new ArrayList<>();
    private HttpServer server;

    public WebServer(Library library, LibraryStorage storage, Path page) {
        this.library = library;
        this.storage = storage;
        this.page = page;
        library.setOutput(messages::add);
    }

    // Chỉ nghe trên máy này: API không có đăng nhập nên không mở ra mạng. Trả về cổng đang dùng.
    public int start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        server.createContext("/", this::handle);
        server.start();
        return server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange http) throws IOException {
        try (http) {
            String path = http.getRequestURI().getPath();
            boolean get = http.getRequestMethod().equals("GET");
            if (!isLocalHost(http)) {
                send(http, 403, "text/plain", "Chỉ mở được qua localhost.");
            } else if (get && (path.equals("/") || path.equals("/index.html"))) {
                if (Files.exists(page)) send(http, 200, "text/html", Files.readString(page));
                else send(http, 404, "text/plain", "Không thấy " + page + ". Hãy chạy từ thư mục gốc của dự án.");
            } else if (get && path.equals("/api/state")) {
                library.refreshHolds();
                messages.clear();
                send(http, 200, "application/json", Json.state(library));
            } else if (!get && path.startsWith("/api/")) {
                command(http, path.substring("/api/".length()));
            } else {
                send(http, 404, "text/plain", "Không có địa chỉ này.");
            }
        }
    }

    private void command(HttpExchange http, String action) throws IOException {
        // Trang web khác không gắn được header riêng này, nên không thể gửi lệnh thay người dùng
        if (!http.getRequestMethod().equals("POST") || http.getRequestHeaders().getFirst("X-Library") == null) {
            send(http, 403, "text/plain", "Cần POST kèm header X-Library.");
            return;
        }
        byte[] body = http.getRequestBody().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) {
            send(http, 413, "text/plain", "Nội dung quá dài.");
            return;
        }
        messages.clear();
        boolean ok;
        try {
            ok = run(action, parseForm(new String(body, StandardCharsets.UTF_8)));
        } catch (IllegalArgumentException e) {
            ok = false;
            messages.add(e.getMessage());
        }
        if (ok) {
            try {
                storage.save(library);
            } catch (IOException e) {
                messages.add("Không lưu được dữ liệu: " + e.getMessage());
            }
        }
        send(http, 200, "application/json", "{\"ok\":" + ok + ",\"messages\":" + Json.array(messages, Json::text)
                + ",\"state\":" + Json.state(library) + "}");
    }

    private boolean run(String action, Map<String, String> form) {
        return switch (action) {
            case "borrow" -> withUserAndBook(form, library::borrowBook);
            case "return" -> withUserAndBook(form, library::returnBook);
            case "renew" -> withUserAndBook(form, library::renewBook);
            case "reserve" -> withUserAndBook(form, library::reserveBook);
            case "cancel" -> withUserAndBook(form, library::cancelReservation);
            case "addBook" -> addBook(form);
            case "removeBook" -> {
                Book book = library.findBookById(need(form, "id"));
                if (book == null) throw new IllegalArgumentException("Không tìm thấy sách.");
                boolean removed = library.removeBook(book);
                if (removed) messages.add("Đã xóa sách '" + book.getTitle() + "'.");
                yield removed;
            }
            case "addUser" -> {
                User user = new User(need(form, "id"), need(form, "name"));
                boolean added = library.addUser(user);
                if (added) messages.add("Đã thêm user: " + user.getId() + " - " + user.getName());
                yield added;
            }
            default -> throw new IllegalArgumentException("Không có lệnh " + action + ".");
        };
    }

    private boolean addBook(Map<String, String> form) {
        String id = need(form, "id"), title = need(form, "title"), author = need(form, "author");
        Book book = need(form, "type").equals("ebook")
                ? new Ebook(id, title, author, form.getOrDefault("link", ""))
                : new PrintedBook(id, title, author, number(form, "shelf", 0), number(form, "copies", 1));
        boolean added = library.addBook(book);
        if (added) messages.add("Đã thêm sách: " + book.getInfo());
        return added;
    }

    private boolean withUserAndBook(Map<String, String> form, BiPredicate<User, Book> action) {
        User user = library.findUserById(need(form, "user"));
        Book book = library.findBookById(need(form, "book"));
        if (user == null || book == null) throw new IllegalArgumentException("Không tìm thấy user hoặc sách.");
        return action.test(user, book);
    }

    private static String need(Map<String, String> form, String key) {
        String value = form.getOrDefault(key, "").trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Thiếu thông tin: " + key + ".");
        return value;
    }

    private static int number(Map<String, String> form, String key, int min) {
        try {
            int value = Integer.parseInt(need(form, key));
            if (value >= min && value <= 9999) return value;
        } catch (NumberFormatException e) {
            // rơi xuống thông báo bên dưới
        }
        throw new IllegalArgumentException((key.equals("shelf") ? "Số kệ" : "Số bản") + " phải là số từ " + min + " đến 9999.");
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> form = new HashMap<>();
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) form.put(decode(pair.substring(0, eq)), decode(pair.substring(eq + 1)));
        }
        return form;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    // Tên miền lạ trỏ về 127.0.0.1 (DNS rebinding) sẽ mang Host khác localhost
    private static boolean isLocalHost(HttpExchange http) {
        String host = http.getRequestHeaders().getFirst("Host");
        return host != null && host.matches("(localhost|127\\.0\\.0\\.1)(:\\d+)?");
    }

    private static void send(HttpExchange http, int status, String type, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        http.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        http.getResponseHeaders().set("Cache-Control", "no-store");
        http.sendResponseHeaders(status, bytes.length);
        http.getResponseBody().write(bytes);
    }
}
