package ru.linkshortener;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URI;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

public final class Cli {

    public interface Browser {
        void open(URI uri) throws Exception;
    }

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final String HELP =
            """
            Команды:
              create <url> [лимит]   создать короткую ссылку
              open <ссылка>          перейти по короткой ссылке (можно ввести ссылку без open)
              list                   показать свои ссылки
              edit <ссылка> limit <n>  изменить лимит переходов
              edit <ссылка> url <url>  изменить исходный адрес
              delete <ссылка>        удалить свою ссылку
              whoami                 показать свой UUID
              newuser                следующий create создаст нового пользователя
              switch <uuid>          вернуться к своему UUID
              help                   эта справка
              exit                   выход
            Пример: create https://habr.com/ru/hubs/programming/articles/ 5
            """;

    private final LinkService service;
    private final Browser browser;
    private final PrintWriter out;
    private final String baseUrl;
    private UUID user;

    public Cli(LinkService service, Browser browser, PrintWriter out, String baseUrl) {
        this.service = service;
        this.browser = browser;
        this.out = out;
        this.baseUrl = baseUrl;
    }

    public void run(BufferedReader in) throws IOException {
        out.println("Сервис сокращения ссылок. Введите help для списка команд.");
        String line;
        do {
            out.print("> ");
            out.flush();
            line = in.readLine();
        } while (line != null && execute(line));
    }

    public boolean execute(String line) {
        String[] args = line.replace("\uFEFF", "").trim().split("\\s+");
        try {
            switch (args[0]) {
                case "" -> {}
                case "exit" -> {
                    out.println("До свидания.");
                    return false;
                }
                case "help" -> out.print(HELP);
                case "create" -> create(args);
                case "open" -> open(arg(args, 1, "open <ссылка>"));
                case "list" -> list();
                case "edit" -> edit(args);
                case "delete" -> {
                    service.delete(currentUser(), arg(args, 1, "delete <ссылка>"));
                    out.println("Ссылка удалена.");
                }
                case "whoami" -> out.println("Ваш UUID: " + currentUser());
                case "newuser" -> {
                    user = null;
                    out.println("Следующая команда create создаст нового пользователя.");
                }
                case "switch" -> switchUser(arg(args, 1, "switch <uuid>"));
                default -> {
                    if (args.length == 1
                            && args[0].replaceFirst("^https?://", "").startsWith(baseUrl + "/")) {
                        open(args[0]);
                    } else {
                        out.println("Неизвестная команда. Введите help.");
                    }
                }
            }
        } catch (RuntimeException e) {
            out.println("Ошибка: " + e.getMessage());
        }
        out.flush();
        return true;
    }

    private void create(String[] args) {
        String url = arg(args, 1, "create <url> [лимит]");
        Integer limit = args.length > 2 ? number(args[2]) : null;
        LinkService.validateUrl(url);
        if (user == null) {
            user = service.newUser();
            out.println("Создан пользователь. Ваш UUID: " + user + " (сохраните его для команды switch)");
        }
        ShortLink link = service.create(user, url, limit);
        out.println("Короткая ссылка: " + service.shortUrl(link));
        out.println("Лимит переходов: " + link.clickLimit() + ", действует до " + TIME.format(link.expiresAt()));
    }

    private void open(String shortUrl) {
        ShortLink link = service.open(shortUrl);
        out.println("Переход " + link.clicks() + " из " + link.clickLimit() + ": " + link.url());
        try {
            browser.open(URI.create(link.url()));
        } catch (Exception e) {
            out.println("Не удалось открыть браузер, откройте адрес вручную.");
        }
    }

    private void list() {
        List<ShortLink> links = service.list(currentUser());
        if (links.isEmpty()) {
            out.println("У вас нет ссылок.");
        }
        for (ShortLink link : links) {
            out.println(service.shortUrl(link) + " | переходов " + link.clicks() + "/" + link.clickLimit() + " | до "
                    + TIME.format(link.expiresAt()) + " | " + link.url());
        }
    }

    private void edit(String[] args) {
        if (args.length != 4) {
            throw new LinkException("Использование: edit <ссылка> limit <n> или edit <ссылка> url <url>");
        }
        ShortLink link =
                switch (args[2]) {
                    case "limit" -> service.setClickLimit(currentUser(), args[1], number(args[3]));
                    case "url" -> service.setUrl(currentUser(), args[1], args[3]);
                    default -> throw new LinkException("Можно изменить только limit или url.");
                };
        out.println("Готово: " + service.shortUrl(link) + " | лимит " + link.clickLimit() + " | " + link.url());
    }

    private void switchUser(String raw) {
        UUID id;
        try {
            id = UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw new LinkException("Некорректный UUID.");
        }
        if (!service.userExists(id)) {
            throw new LinkException("Пользователь с таким UUID не найден.");
        }
        user = id;
        out.println("Текущий пользователь: " + id);
    }

    private UUID currentUser() {
        if (user == null) {
            throw new LinkException("Пользователь не выбран. Создайте ссылку (create) или выполните switch <uuid>.");
        }
        return user;
    }

    private static String arg(String[] args, int index, String usage) {
        if (args.length <= index) {
            throw new LinkException("Использование: " + usage);
        }
        return args[index];
    }

    private static int number(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new LinkException("Лимит должен быть целым числом.");
        }
    }
}