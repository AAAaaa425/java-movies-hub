package ru.practicum.moviehub.http;

import com.google.gson.JsonSyntaxException;
import com.sun.net.httpserver.HttpExchange;
import ru.practicum.moviehub.model.Movie;
import ru.practicum.moviehub.store.MoviesStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

public class MoviesHandler extends BaseHttpHandler {

    private final MoviesStore store;

    public MoviesHandler(MoviesStore store) {
        this.store = store;
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        String query = ex.getRequestURI().getQuery();

        try {
            if (path.equals("/movies") || path.equals("/movies/")) {
                handleCollection(ex, method, query);
            } else if (path.startsWith("/movies/")) {
                String idPart = path.substring("/movies/".length());
                handleById(ex, method, idPart);
            } else {
                sendError(ex, 404, "Не найдено");
            }
        } catch (Exception e) {
            sendError(ex, 500, "Внутренняя ошибка сервера");
        }
    }

    private void handleCollection(HttpExchange ex, String method, String query) throws IOException {
        if (method.equalsIgnoreCase("GET")) {
            if (query != null && !query.isEmpty()) {
                handleYearFilter(ex, query);
            } else {
                sendJson(ex, 200, GSON.toJson(store.getAll()));
            }
        } else if (method.equalsIgnoreCase("POST")) {
            handleAdd(ex);
        } else {
            sendError(ex, 405, "Метод не поддерживается");
        }
    }

    private void handleYearFilter(HttpExchange ex, String query) throws IOException {
        String yearStr = null;
        for (String param : query.split("&")) {
            if (param.startsWith("year=")) {
                yearStr = param.substring("year=".length());
                break;
            }
        }

        if (yearStr == null) {
            sendError(ex, 400, "Некорректный параметр запроса — 'year'");
            return;
        }

        int year;
        try {
            year = Integer.parseInt(yearStr);
        } catch (NumberFormatException e) {
            sendError(ex, 400, "Некорректный параметр запроса — 'year'");
            return;
        }

        sendJson(ex, 200, GSON.toJson(store.findByYear(year)));
    }

    private void handleAdd(HttpExchange ex) throws IOException {
        String contentType = ex.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.toLowerCase().contains("application/json")) {
            sendError(ex, 415, "Unsupported Media Type");
            return;
        }

        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        Movie movie;
        try {
            movie = GSON.fromJson(body, Movie.class);
        } catch (JsonSyntaxException e) {
            sendError(ex, 400, "Некорректный JSON");
            return;
        }

        if (movie == null) {
            sendError(ex, 400, "Некорректный JSON");
            return;
        }

        List<String> details = new ArrayList<>();

        String title = movie.getTitle();
        if (title == null || title.isBlank()) {
            details.add("название не должно быть пустым");
        } else if (title.length() > 100) {
            details.add("название не должно превышать 100 символов");
        }

        int maxYear = Year.now().getValue() + 1;
        if (movie.getYear() < 1888 || movie.getYear() > maxYear) {
            details.add("год должен быть между 1888 и " + maxYear);
        }

        if (!details.isEmpty()) {
            sendError(ex, 422, "Ошибка валидации", details);
            return;
        }

        Movie created = store.add(movie);
        sendJson(ex, 201, GSON.toJson(created));
    }

    private void handleById(HttpExchange ex, String method, String idPart) throws IOException {
        int id;
        try {
            id = Integer.parseInt(idPart);
        } catch (NumberFormatException e) {
            sendError(ex, 400, "Некорректный ID");
            return;
        }

        if (method.equalsIgnoreCase("GET")) {
            Movie movie = store.getById(id);
            if (movie == null) {
                sendError(ex, 404, "Фильм не найден");
                return;
            }
            sendJson(ex, 200, GSON.toJson(movie));
        } else if (method.equalsIgnoreCase("DELETE")) {
            if (store.delete(id)) {
                sendNoContent(ex);
            } else {
                sendError(ex, 404, "Фильм не найден");
            }
        } else {
            sendError(ex, 405, "Метод не поддерживается");
        }
    }
}