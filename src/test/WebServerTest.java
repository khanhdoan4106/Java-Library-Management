package test;

import main.model.Ebook;
import main.model.PrintedBook;
import main.model.User;
import main.service.Library;
import main.service.LibraryStorage;
import main.web.WebServer;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

// Gọi API thật qua HTTP. Chạy: java -cp out test.WebServerTest
public class WebServerTest {
    private static int passed, failed;
    private static String base;
    private static final HttpClient client = HttpClient.newHttpClient();

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("library-web");
        Path data = dir.resolve("data.txt"), page = dir.resolve("index.html");
        Files.writeString(page, "<h1>Thư viện</h1>");
        Library lib = new Library(() -> LocalDate.of(2026, 1, 1));
        lib.addBook(new PrintedBook("B1", "Tên \"có\" nháy\nvà xuống dòng", "Tác giả", 3, 1));
        lib.addBook(new Ebook("E1", "Ebook", "Ai đó", "link"));
        lib.addUser(new User("U1", "An"));
        lib.addUser(new User("U2", "Bình"));
        WebServer server = new WebServer(lib, new LibraryStorage(data), page);
        base = "http://localhost:" + server.start(0);
        try {
            check("trang chủ", get("/").body().equals("<h1>Thư viện</h1>"));
            check("địa chỉ lạ", get("/../data.txt").statusCode() == 404 && get("/data.txt").statusCode() == 404);
            String state = get("/api/state").body();
            check("JSON thoát ký tự", state.contains("Tên \\\"có\\\" nháy\\u000avà xuống dòng"));
            check("ngày của thư viện", state.startsWith("{\"today\":\"2026-01-01\""));

            String borrowed = post("borrow", "user", "U1", "book", "b1").body();
            check("mượn được", borrowed.startsWith("{\"ok\":true") && borrowed.contains("hạn trả: 2026-01-15"));
            check("lưu ra tệp", Files.readString(data).contains("RECORD\tU1\tB1"));
            check("hết bản thì báo", post("borrow", "user", "U2", "book", "B1").body().contains("không có sẵn"));
            check("đặt trước", post("reserve", "user", "U2", "book", "B1").body().contains("đứng thứ 1"));
            check("không gia hạn khi có người chờ", post("renew", "user", "U1", "book", "B1").body().startsWith("{\"ok\":false"));
            check("trả rồi giữ cho người chờ", post("return", "user", "U1", "book", "B1").body().contains("Giữ 'Tên"));
            check("huỷ đặt trước", post("cancel", "user", "U2", "book", "B1").body().contains("\"holds\":[]"));

            check("thêm sách có dấu", post("addBook", "type", "printed", "id", "B2", "title", "Lập trình & C++", "author", "Đỗ",
                    "shelf", "1", "copies", "2").body().contains("\"title\":\"Lập trình & C++\""));
            check("số bản sai", post("addBook", "type", "printed", "id", "B3", "title", "x", "author", "y",
                    "shelf", "1", "copies", "0").body().contains("Số bản phải là số"));
            check("thiếu tên sách", post("addBook", "type", "ebook", "id", "B3", "title", " ", "author", "y").body().contains("Thiếu thông tin"));
            check("trùng mã", post("addUser", "id", "u1", "name", "Khác").body().contains("đã tồn tại"));
            check("xoá sách", post("removeBook", "id", "B2").body().contains("Đã xóa sách"));
            check("lệnh lạ", post("format", "x", "1").body().startsWith("{\"ok\":false"));

            HttpRequest noHeader = HttpRequest.newBuilder(URI.create(base + "/api/removeBook"))
                    .POST(HttpRequest.BodyPublishers.ofString("id=E1")).build();
            check("trang khác không gửi lệnh được", send(noHeader).statusCode() == 403 && lib.findBookById("E1") != null);
            check("nội dung quá dài", post("addUser", "id", "U9", "name", "x".repeat(20_000)).statusCode() == 413);
        } finally {
            server.stop();
            for (Path file : new Path[]{data, page, dir}) Files.deleteIfExists(file);
        }
        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed > 0 ? 1 : 0);
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base + path)).build());
    }

    private static HttpResponse<String> post(String action, String... pairs) throws Exception {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < pairs.length; i += 2) {
            body.append(i > 0 ? "&" : "").append(pairs[i]).append('=')
                    .append(URLEncoder.encode(pairs[i + 1], StandardCharsets.UTF_8));
        }
        return send(HttpRequest.newBuilder(URI.create(base + "/api/" + action)).header("X-Library", "1")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build());
    }

    private static HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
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
