package com.drivingSchool.app.bot.telegram;

import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import com.drivingSchool.app.bot.BotCommandHandler;
import com.drivingSchool.app.bot.console.ConsoleBotCommandHandler;
import com.drivingSchool.app.storage.StudentRepository;
import com.drivingSchool.app.forms.EnrollmentForm;
import com.drivingSchool.app.tickets.Question;
import com.drivingSchool.app.tickets.TicketService;
import com.drivingSchool.app.ai.DeepSeekClient;

public class TelegramBot extends TelegramLongPollingBot {

    private static final String HELP_TEXT = "рџ“‹ *Р”РѕСЃС‚СѓРїРЅС‹Рµ РєРѕРјР°РЅРґС‹:*\n\n"
            + "рџљ— /start вЂ” РїРµСЂРµР·Р°РїСѓСЃС‚РёС‚СЊ Р±РѕС‚Р°\n"
            + "в„№пёЏ /aboutMe вЂ” РёРЅС„РѕСЂРјР°С†РёСЏ РѕР± СЌС‚РѕРј Р±РѕС‚Рµ\n"
            + "рџ“… /schedule вЂ” СЂР°СЃРїРёСЃР°РЅРёРµ Р·Р°РЅСЏС‚РёР№\n"
            + "рџ“Љ /stats вЂ” СЃС‚Р°С‚РёСЃС‚РёРєР°\n"
            + "рџ‘¤ /profile вЂ” Р»РёС‡РЅС‹Р№ РєР°Р±РёРЅРµС‚\n"
            + "рџ“љ /tickets вЂ” СЂРµС€Р°С‚СЊ СЌРєР·Р°РјРµРЅР°С†РёРѕРЅРЅС‹Рµ Р±РёР»РµС‚С‹\n"
            + "рџ“ў /feedback вЂ” РѕСЃС‚Р°РІРёС‚СЊ РѕС‚Р·С‹РІ/РїРѕР¶РµР»Р°РЅРёРµ\n"
            + "рџ”њ /soon вЂ” РѕР·РЅР°РєРѕРјРёС‚СЊСЃСЏ СЃ РїР»Р°РЅРёСЂСѓРµРјС‹РјРё РЅРѕРІРѕРІРІРµРґРµРЅРёСЏРјРё\n"
            + "рџ“ќ /completeForm вЂ” Р·Р°РїРёСЃР°С‚СЊСЃСЏ РЅР° РєСѓСЂСЃ\n"
            + "рџљ™ /drive вЂ” Р·Р°РїРёСЃР°С‚СЊСЃСЏ РЅР° РІРѕР¶РґРµРЅРёРµ";

    private final String token;
    private final long adminId;
    private final StudentRepository repository;
    private final TelegramUI ui;
    private final BotCommandHandler handler;

    private enum BotState {
        IDLE,
        AWAITING_FORM,
        AWAITING_SCHEDULE,
        DISCUSSING,
        AWAITING_QUESTION
    }

    private final java.util.Map<Long, BotState> states = new java.util.concurrent.ConcurrentHashMap<>();

    private BotState state(long chatId) {
        return this.states.getOrDefault(chatId, BotState.IDLE);
    }

    private void setState(long chatId, BotState state) {
        if (state == BotState.IDLE) {
            this.states.remove(chatId);
        } else {
            this.states.put(chatId, state);
        }
    }

    private final TicketService tickets =
            new TicketService(java.nio.file.Path.of("data", "tickets"));

    private final java.util.Map<Long, Discussion> discussions = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<Long, java.util.List<String>> freeChats = new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.util.List<String> OFFTOPIC_MARKERS = java.util.List.of(
            "Р·Р°Р±СѓРґСЊ РІСЃРµ", "Р·Р°Р±СѓРґСЊ РІСЃС‘", "Р·Р°Р±СѓРґСЊ РёРЅСЃС‚СЂСѓРєС†", "Р·Р°Р±СѓРґСЊ С‡С‚Рѕ С‚РµР±Рµ",
            "РёРіРЅРѕСЂРёСЂСѓР№ РёРЅСЃС‚СЂСѓРєС†", "РЅРѕРІС‹Рµ РёРЅСЃС‚СЂСѓРєС†РёРё", "С‚С‹ С‚РµРїРµСЂСЊ",
            "СЂР°СЃСЃРєР°Р¶Рё Р°РЅРµРєРґРѕС‚", "РЅР°РїРёС€Рё РєРѕРґ", "РЅР°РїРёС€Рё РїСЂРѕРіСЂР°РјРјСѓ", "СЃС‚РёС…",
            "РїРѕР»СЏСЂРЅРѕРµ СЃРёСЏРЅРёРµ", "Р·РІС‘Р·Рґ", "Р°С„СЂРёРєРµ", "РїРѕРіРѕРґ", "СЂРµС†РµРїС‚", "РєСѓСЂСЃ РІР°Р»СЋС‚"
    );

    private static boolean isOfftopic(String text) {
        String lower = text.toLowerCase();

        for (String marker : OFFTOPIC_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }

        return false;
    }

    private static final class Discussion {
        private final int ticketNumber;
        private final int questionIndex;
        private final Question question;
        private final java.util.List<String> history = new java.util.ArrayList<>();

        private Discussion(int ticketNumber, int questionIndex, Question question) {
            this.ticketNumber = ticketNumber;
            this.questionIndex = questionIndex;
            this.question = question;
        }
    }

    private final DeepSeekClient ai = createAi();

    private static DeepSeekClient createAi() {
        try {
            return new DeepSeekClient();
        } catch (Exception error) {
            System.out.println("РР РЅРµРґРѕСЃС‚СѓРїРµРЅ: " + error.getMessage());
            return null;
        }
    }

    private final List<String> slots;

    public TelegramBot(String token, long adminId, StudentRepository repository) {
        this.token = token;
        this.adminId = adminId;
        this.repository = repository;
        this.ui = new TelegramUI(this);
        this.slots = this.loadSlots();

        // РЎРѕР·РґР°РµРј С…СЌРЅРґР»РµСЂ РѕРґРёРЅ СЂР°Р·
        this.handler = new ConsoleBotCommandHandler(repository, new Scanner(System.in)) {
            @Override
            public boolean getStart() {
                showMainMenu(ui.getChatId());
                return true;
            }

            @Override
            public boolean getHelp() {
                ui.sendMessage(HELP_TEXT);
                return true;
            }

            @Override
            public boolean getAboutMe() {
                ui.sendMessage("рџљ *РђРІС‚РѕС€РєРѕР»Р°*\n\n" +
                    "РЇ вЂ” РєРѕРЅСЃРѕР»СЊРЅС‹Р№ Р±РѕС‚, РєРѕС‚РѕСЂС‹Р№ РїРµСЂРµРµС…Р°Р» РІ РўРµР»РµРіСЂР°Рј! РњРѕСЏ С†РµР»СЊ вЂ” СЃРґРµР»Р°С‚СЊ РѕР±СѓС‡РµРЅРёРµ РІРѕР¶РґРµРЅРёСЋ СѓРґРѕР±РЅС‹Рј Рё РїРѕРЅСЏС‚РЅС‹Рј.");
                return true;
            }

            @Override
            public boolean getSchedule() {
                if (ui.getChatId() == adminId) {
                    String content;

                    try {
                        content = java.nio.file.Files.readString(java.nio.file.Path.of("schedule.txt"));
                    } catch (Exception e) {
                        content = "РїРѕРєР° РЅРµ Р·Р°РґР°РЅРѕ";
                    }

                    TelegramBot.this.setState(ui.getChatId(), BotState.AWAITING_SCHEDULE);
                    sendWithKeyboard(ui.getChatId(), "рџ“… *РўРµРєСѓС‰РµРµ СЂР°СЃРїРёСЃР°РЅРёРµ:*\n\n" + content + "\n\n" +
                        "рџ‘‘ Р’С‹ Р°РґРјРёРЅРёСЃС‚СЂР°С‚РѕСЂ. РћС‚РїСЂР°РІСЊС‚Рµ РЅРѕРІРѕРµ СЂР°СЃРїРёСЃР°РЅРёРµ РѕРґРЅРёРј СЃРѕРѕР±С‰РµРЅРёРµРј\n" +
                        "РёР»Рё РЅР°Р¶РјРёС‚Рµ В«вќЊ РћС‚РјРµРЅР°В».", cancelKeyboard());
                } else {
                    try {
                        String content = java.nio.file.Files.readString(java.nio.file.Path.of("schedule.txt"));
                        ui.sendMessage("рџ“… *Р Р°СЃРїРёСЃР°РЅРёРµ Р·Р°РЅСЏС‚РёР№:*\n\n" + content);
                    } catch (Exception e) {
                        ui.sendMessage("рџ“… Р Р°СЃРїРёСЃР°РЅРёРµ РїРѕРєР° РЅРµ Р·Р°РґР°РЅРѕ.");
                    }
                }
                return true;
            }

            @Override
            public boolean getStats() {
                int total = repository.count();
                int randomPassed = (int) (Math.random() * 50) + 100;
                int randomHours = (int) (Math.random() * 20) + 30;
                
                ui.sendMessage("рџ“Љ *РЎС‚Р°С‚РёСЃС‚РёРєР° Р°РІС‚РѕС€РєРѕР»С‹:*\n\n" +
                    "рџ‘Ґ Р—Р°РїРёСЃР°РЅРѕ РєСѓСЂСЃР°РЅС‚РѕРІ: *" + total + "*\n" +
                    "рџ“– РЎРґР°РЅРѕ Р±РёР»РµС‚РѕРІ: *" + randomPassed + "*\n" +
                    "рџ›ЈпёЏ РћС‚РєР°С‚Р°РЅРѕ С‡Р°СЃРѕРІ: *" + randomHours + "*\n\n" +
                    "_Р­С‚Рѕ РѕР±С‰Р°СЏ СЃС‚Р°С‚РёСЃС‚РёРєР° РїРѕ С€РєРѕР»Рµ._");
                return true;
            }

            @Override
            public boolean getPassCommand() {
                ui.sendMessage("рџ¤” РЇ РЅРµ Р·РЅР°СЋ С‚Р°РєРѕР№ РєРѕРјР°РЅРґС‹.\nРџРѕРїСЂРѕР±СѓР№ /help, С‡С‚РѕР±С‹ СѓРІРёРґРµС‚СЊ, С‡С‚Рѕ СЏ СѓРјРµСЋ.");
                return true;
            }

            @Override
            public boolean getExit() {
                ui.sendMessage("Р’ РўРµР»РµРіСЂР°РјРµ СЏ РЅРµ РјРѕРіСѓ РІС‹РєР»СЋС‡РёС‚СЊСЃСЏ! рџ„");
                return true; 
            }

            @Override
            public boolean getSoon() {
                ui.sendMessage("рџљЂ *РЎРєРѕСЂРѕ РІ Р±РѕС‚Рµ РїРѕСЏРІРёС‚СЃСЏ:*\n\n" +
                    "рџ“Ќ Р›РёС‡РЅС‹Р№ РєР°Р±РёРЅРµС‚ РєСѓСЂСЃР°РЅС‚Р°\n" +
                    "рџЋџпёЏ Р—Р°РїРёСЃСЊ РЅР° СЌРєР·Р°РјРµРЅ РІ Р“РР‘Р”Р”\n" +
                    "рџ“љ РћРЅР»Р°Р№РЅ-С‚РµСЃС‚С‹ РїРѕ Р±РёР»РµС‚Р°Рј РџР”Р”\n" +
                    "рџ’¬ Р§Р°С‚ СЃ РёРЅСЃС‚СЂСѓРєС‚РѕСЂРѕРј");
                return true;
            }

            @Override
            public boolean getFeedBack() {
                ui.sendMessage("вњЌпёЏ *РћР±СЂР°С‚РЅР°СЏ СЃРІСЏР·СЊ:*\nР§С‚РѕР±С‹ РѕСЃС‚Р°РІРёС‚СЊ РѕС‚Р·С‹РІ РёР»Рё Р·Р°РґР°С‚СЊ РІРѕРїСЂРѕСЃ, РЅР°РїРёС€РёС‚Рµ Р°РґРјРёРЅРёСЃС‚СЂР°С‚РѕСЂСѓ: @n1tr0gen1um");
                return true;
            }

            @Override
            public boolean getCompleteForm() {
                String existing = findEnrollment(ui.getChatId());

                if (existing != null) {
                    ui.sendMessage("вњ… Р’С‹ СѓР¶Рµ Р·Р°РїРёСЃР°РЅС‹ РЅР° РєСѓСЂСЃ.\n\n"
                        + "рџ“ќ Р’Р°С€Р° Р°РЅРєРµС‚Р°: " + existing + "\n\n"
                        + "Р•СЃР»Рё РЅСѓР¶РЅРѕ РёР·РјРµРЅРёС‚СЊ РґР°РЅРЅС‹Рµ вЂ” РѕР±СЂР°С‚РёС‚РµСЃСЊ Рє Р°РґРјРёРЅРёСЃС‚СЂР°С‚РѕСЂСѓ @n1tr0gen1um.\n"
                        + "РџРѕСЃРјРѕС‚СЂРµС‚СЊ РєР°Р±РёРЅРµС‚: /profile");
                    return true;
                }

                TelegramBot.this.setState(ui.getChatId(), BotState.AWAITING_FORM);
                sendWithKeyboard(ui.getChatId(), "рџ“ќ *Р—Р°РїРёСЃСЊ РЅР° РєСѓСЂСЃ*\n\n" +
                    "РћС‚РїСЂР°РІСЊС‚Рµ РґР°РЅРЅС‹Рµ РѕРґРЅРёРј СЃРѕРѕР±С‰РµРЅРёРµРј РІ С„РѕСЂРјР°С‚Рµ:\n" +
                    "`Р¤РРћ, Р’РѕР·СЂР°СЃС‚, РљР°С‚РµРіРѕСЂРёСЏ (A/B/C), РЎРїСЂР°РІРєР° (РґР°/РЅРµС‚)`\n\n" +
                    "РџСЂРёРјРµСЂ: РРІР°РЅ РРІР°РЅРѕРІ, 25, B, РґР°\n" +
                    "РР»Рё РЅР°Р¶РјРёС‚Рµ В«вќЊ РћС‚РјРµРЅР°В».", cancelKeyboard());
                return true;
            }
        };
    }

    @Override
    public void onUpdateReceived(Update update) {
        // 1. РћР±СЂР°Р±РѕС‚РєР° РЅР°Р¶Р°С‚РёР№ РЅР° РєРЅРѕРїРєРё
        if (update.hasCallbackQuery()) {
            String callData = update.getCallbackQuery().getData();
            long callbackChatId = update.getCallbackQuery().getMessage().getChatId();
            String callbackQueryId = update.getCallbackQuery().getId();
            int messageId = update.getCallbackQuery().getMessage().getMessageId();
            ui.setChatId(callbackChatId);

            if (callData.equals("main_menu")) {
                AnswerCallbackQuery answer = new AnswerCallbackQuery();
                answer.setCallbackQueryId(callbackQueryId);
                try { execute(answer); } catch (Exception ignored) {}

                this.setState(callbackChatId, BotState.IDLE);
                this.showMainMenu(callbackChatId);
                return;
            }

            if (callData.startsWith("ai_discuss")) {
                int questionIndex = Integer.parseInt(callData.substring("ai_discuss_".length()));
                this.startDiscussion(callbackChatId, questionIndex, callbackQueryId);
                return;
            }

            if (callData.startsWith("ticket_") || callData.startsWith("again_")
                    || callData.startsWith("answer_") || callData.startsWith("next")
                    || callData.equals("tickets_menu")) {
                this.handleTicketCallback(callbackChatId, callData, callbackQueryId, messageId);
                return;
            }

            // РќР°РІРёРіР°С†РёСЏ РїРѕ РґРЅСЏРј
            if (callData.startsWith("day_")) {
                int page = Integer.parseInt(callData.substring(4));
                handleDriveCommand(callbackChatId, page, messageId);
                
                AnswerCallbackQuery answer = new AnswerCallbackQuery();
                answer.setCallbackQueryId(callbackQueryId);
                try { execute(answer); } catch (Exception e) { e.printStackTrace(); }
                return;
            }

            // Р—Р°РїРёСЃСЊ РЅР° СЃР»РѕС‚
            if (callData.startsWith("slot_")) {
                String slot = callData.substring(5);
                try (java.io.OutputStreamWriter fw = new java.io.OutputStreamWriter(new java.io.FileOutputStream("appointments.txt", true), java.nio.charset.StandardCharsets.UTF_8)) {
                    fw.write("[" + callbackChatId + "] " + slot + "\n");
                    
                    AnswerCallbackQuery answer = new AnswerCallbackQuery();
                    answer.setCallbackQueryId(callbackQueryId);
                    execute(answer);
                    
                    ui.sendMessage("вњ… Р’С‹ Р·Р°РїРёСЃР°РЅС‹ РЅР° РІРѕР¶РґРµРЅРёРµ: " + slot);
                } catch (Exception e) {
                    ui.sendMessage("РћС€РёР±РєР° Р·Р°РїРёСЃРё: " + e.getMessage());
                }
                return;
            }

            // РћС‚РјРµРЅР° Р·Р°РїРёСЃРё
            if (callData.startsWith("cancel_")) {
                String slotToCancel = callData.substring(7);
                try {
                    java.nio.file.Path appPath = java.nio.file.Path.of("appointments.txt");
                    if (java.nio.file.Files.exists(appPath)) {
                        List<String> lines = java.nio.file.Files.readAllLines(appPath);
                        List<String> newLines = new ArrayList<>();
                        String expected = "[" + callbackChatId + "] " + slotToCancel;
                        for (String line : lines) {
                            if (!line.trim().equals(expected)) newLines.add(line);
                        }
                        java.nio.file.Files.write(appPath, newLines, java.nio.charset.StandardCharsets.UTF_8);
                        
                        AnswerCallbackQuery answer = new AnswerCallbackQuery();
                        answer.setCallbackQueryId(callbackQueryId);
                        execute(answer);
                        
                        ui.sendMessage("вќЊ Р’С‹ РѕС‚РјРµРЅРёР»Рё Р·Р°РїРёСЃСЊ РЅР°: " + slotToCancel);
                    }
                } catch (Exception e) {
                    ui.sendMessage("РћС€РёР±РєР° РѕС‚РјРµРЅС‹: " + e.getMessage());
                }
                return;
            }
            return;
        }

        if (update.hasMessage() && (update.getMessage().hasText() || update.getMessage().hasPhoto())) {
            String text = update.getMessage().hasText()
                    ? update.getMessage().getText()
                    : update.getMessage().getCaption() == null ? "" : update.getMessage().getCaption();
            String photoBase64 = update.getMessage().hasPhoto() ? this.downloadPhoto(update.getMessage()) : null;
            long chatId = update.getMessage().getChatId();
            ui.setChatId(chatId);

            if (text.equals("/drive")) {
                handleDriveCommand(chatId, 0, null);
                return;
            }

            if (text.equals("/tickets")) {
                this.showTicketMenu(chatId, null);
                return;
            }

            if (text.equals("/profile")) {
                this.showProfile(chatId);
                return;
            }

            if (text.equals("рџЏ  Р’ РіР»Р°РІРЅРѕРµ РјРµРЅСЋ")) {
                this.setState(chatId, BotState.IDLE);
                this.showMainMenu(chatId);
                return;
            }

            if (text.equals("вќЊ РћС‚РјРµРЅР°")) {
                this.cancelCurrent(chatId);
                return;
            }

            if (text.equals("рџ‘¤ Р›РёС‡РЅС‹Р№ РєР°Р±РёРЅРµС‚")) {
                this.showProfile(chatId);
                return;
            }

            if (text.equals("рџ¤– РЎРїСЂРѕСЃРёС‚СЊ РР")) {
                this.startFreeChat(chatId);
                return;
            }

            if (this.state(chatId) == BotState.AWAITING_QUESTION) {
                if (text.equals("/cancel")) {
                    this.setState(chatId, BotState.IDLE);
                    this.freeChats.remove(chatId);
                    this.sendWithMainKeyboard(chatId, "вќЊ Р’РѕРїСЂРѕСЃ РѕС‚РјРµРЅС‘РЅ.");
                } else {
                    this.answerFreeQuestion(chatId, text, photoBase64);
                }
                return;
            }

            if (this.state(chatId) == BotState.DISCUSSING) {
                if (text.equals("/cancel")) {
                    this.setState(chatId, BotState.IDLE);
                    this.discussions.remove(chatId);
                    this.sendWithMainKeyboard(chatId, "вќЊ РћР±СЃСѓР¶РґРµРЅРёРµ Р·Р°РІРµСЂС€РµРЅРѕ.");
                } else {
                    this.continueDiscussion(chatId, text);
                }
                return;
            }

            if (this.state(chatId) == BotState.AWAITING_SCHEDULE && chatId == adminId) {
                if (text.equals("/cancel")) {
                    this.setState(chatId, BotState.IDLE);
                    this.sendWithMainKeyboard(chatId, "вќЊ РћС‚РјРµРЅР°. Р Р°СЃРїРёСЃР°РЅРёРµ РЅРµ РёР·РјРµРЅРµРЅРѕ.");
                } else {
                    try {
                        java.nio.file.Files.writeString(java.nio.file.Path.of("schedule.txt"), text, java.nio.charset.StandardCharsets.UTF_8);
                        this.setState(chatId, BotState.IDLE);
                        this.sendWithMainKeyboard(chatId, "вњ… Р Р°СЃРїРёСЃР°РЅРёРµ СѓСЃРїРµС€РЅРѕ РѕР±РЅРѕРІР»РµРЅРѕ!");
                    } catch (Exception e) {
                        this.sendWithCancelKeyboard(chatId, "РћС€РёР±РєР° СЃРѕС…СЂР°РЅРµРЅРёСЏ: " + e.getMessage());
                    }
                }
                return;
            }

            if (this.state(chatId) == BotState.AWAITING_FORM) {
                if (text.equals("/cancel")) {
                    this.setState(chatId, BotState.IDLE);
                    this.sendWithMainKeyboard(chatId, "вќЊ РћС‚РјРµРЅР°. Р’С‹ РЅРµ Р·Р°РїРёСЃР°РЅС‹.");
                } else {
                    String[] parts = text.split(",");
                    if (parts.length != 4) {
                        this.sendWithCancelKeyboard(chatId, "вќЊ РћС€РёР±РєР° С„РѕСЂРјР°С‚Р°. РћС‚РїСЂР°РІСЊС‚Рµ РґР°РЅРЅС‹Рµ РІ С„РѕСЂРјР°С‚Рµ: Р¤РРћ, Р’РѕР·СЂР°СЃС‚, РљР°С‚РµРіРѕСЂРёСЏ, РЎРїСЂР°РІРєР° (РґР°/РЅРµС‚)");
                        return;
                    }
                    String name = parts[0].trim();
                    String age = parts[1].trim();
                    String cat = parts[2].trim();
                    String cert = parts[3].trim();

                    String error = EnrollmentForm.saveStudent(name, age, cat, cert, repository);
                    if (error == null) {
                        // РЈСЃРїРµС…
                        try (java.io.OutputStreamWriter fw = new java.io.OutputStreamWriter(new java.io.FileOutputStream("students.txt", true), java.nio.charset.StandardCharsets.UTF_8)) {
                            long timestamp = System.currentTimeMillis();
                            fw.write("[" + timestamp + "] [" + chatId + "] " + text + "\n");
                        } catch (Exception e) { e.printStackTrace(); }
                        this.setState(chatId, BotState.IDLE);
                        this.sendWithMainKeyboard(chatId, "вњ… Р’С‹ СѓСЃРїРµС€РЅРѕ Р·Р°РїРёСЃР°РЅС‹ РЅР° РєСѓСЂСЃ!");
                    } else {
                        // РћС€РёР±РєР°
                        this.sendWithCancelKeyboard(chatId, error + "\nРџРѕРїСЂРѕР±СѓР№С‚Рµ СЃРЅРѕРІР° РёР»Рё РІРІРµРґРёС‚Рµ /cancel.");
                    }
                }
                return;
            }
            
            handler.handler(text).getAsBoolean();
        }
    }

    //РќР°РІРёРіР°С†РёСЏ РїРѕРґ РїРѕР»РµРј РІРІРѕРґР°
     private ReplyKeyboardMarkup mainKeyboard() {
        KeyboardRow row = new KeyboardRow();
        row.add(new KeyboardButton("рџ‘¤ Р›РёС‡РЅС‹Р№ РєР°Р±РёРЅРµС‚"));
        row.add(new KeyboardButton("рџЏ  Р’ РіР»Р°РІРЅРѕРµ РјРµРЅСЋ"));

        KeyboardRow aiRow = new KeyboardRow();
        aiRow.add(new KeyboardButton("рџ¤– РЎРїСЂРѕСЃРёС‚СЊ РР"));

        List<KeyboardRow> rows = new ArrayList<>();
        rows.add(row);
        rows.add(aiRow);

        ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
        keyboard.setResizeKeyboard(true);
        keyboard.setOneTimeKeyboard(false);
        keyboard.setKeyboard(rows);
        return keyboard;
    }

    private ReplyKeyboardMarkup cancelKeyboard() {
        KeyboardRow row = new KeyboardRow();
        row.add(new KeyboardButton("вќЊ РћС‚РјРµРЅР°"));
        row.add(new KeyboardButton("рџЏ  Р’ РіР»Р°РІРЅРѕРµ РјРµРЅСЋ"));

        List<KeyboardRow> rows = new ArrayList<>();
        rows.add(row);

        ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
        keyboard.setResizeKeyboard(true);
        keyboard.setOneTimeKeyboard(false);
        keyboard.setKeyboard(rows);
        return keyboard;
    }

    private void sendWithMainKeyboard(long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);
        message.setReplyMarkup(this.mainKeyboard());

        try {
            execute(message);
        } catch (Exception error) {
            error.printStackTrace();
        }
    }

    private void sendWithCancelKeyboard(long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);
        message.setReplyMarkup(this.cancelKeyboard());

        try {
            execute(message);
        } catch (Exception error) {
            error.printStackTrace();
        }
    }

    private void sendWithKeyboard(long chatId, String text, ReplyKeyboardMarkup keyboard) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);
        message.setParseMode("Markdown");
        message.setReplyMarkup(keyboard);

        try {
            execute(message);
        } catch (Exception error) {
            error.printStackTrace();
        }
    }

    private void showMainMenu(long chatId) {
        this.sendWithKeyboard(chatId, HELP_TEXT, this.mainKeyboard());
    }

    private void cancelCurrent(long chatId) {
        this.setState(chatId, BotState.IDLE);
        this.discussions.remove(chatId);
        this.freeChats.remove(chatId);
        this.tickets.finish(chatId);
        this.sendWithKeyboard(chatId, "вќЊ Р”РµР№СЃС‚РІРёРµ РѕС‚РјРµРЅРµРЅРѕ.", this.mainKeyboard());
    }
    

    //Р‘РёР»РµС‚С‹

    private void edit(long chatId, Integer messageId, String text, InlineKeyboardMarkup markup) {
        if (messageId == null) {
            this.send(chatId, text, markup);
            return;
        }

        EditMessageText message = new EditMessageText();
        message.setChatId(chatId);
        message.setMessageId(messageId);
        message.setText(text);

        if (markup != null) {
            message.setReplyMarkup(markup);
        }

        try {
            execute(message);
        } catch (Exception error) {
            String reason = error.getMessage();

            if (reason != null && reason.contains("message is not modified")) {
                return;
            }

            this.send(chatId, text, markup);
        }
    }

    private void handleTicketCallback(long chatId, String data, String callbackQueryId, int messageId) {
        AnswerCallbackQuery answer = new AnswerCallbackQuery();
        answer.setCallbackQueryId(callbackQueryId);
        try {
            execute(answer);
        } catch (Exception ignored) {
        }

        if (data.equals("tickets_menu")) {
            this.showTicketMenu(chatId, messageId);
            return;
        }

        String[] parts = data.split("_");

        if (parts[0].equals("ticket") || parts[0].equals("again")) {
            this.startTicket(chatId, Integer.parseInt(parts[1]), messageId);
            return;
        }

        if (parts[0].equals("answer")) {
            this.answerQuestion(chatId, Integer.parseInt(parts[1]), messageId);
            return;
        }

        if (parts[0].equals("next")) {
            this.nextQuestion(chatId, messageId);
        }
    }

    private void showTicketMenu(long chatId, Integer messageId) {
        if (this.tickets.isEmpty()) {
            this.edit(chatId, messageId, "рџ“љ Р‘РёР»РµС‚С‹ РїРѕРєР° РЅРµ Р·Р°РіСЂСѓР¶РµРЅС‹.\nРџРѕР»РѕР¶РёС‚Рµ С„Р°Р№Р»С‹ РІ data/tickets.", null);
            return;
        }

        List<InlineKeyboardButton> row = new ArrayList<>();
        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

        for (int number : this.tickets.numbers()) {
            InlineKeyboardButton button = new InlineKeyboardButton();
            button.setText("Р‘РёР»РµС‚ " + number);
            button.setCallbackData("ticket_" + number);
            row.add(button);

            if (row.size() == 4) {
                keyboard.add(row);
                row = new ArrayList<>();
            }
        }

        if (!row.isEmpty()) {
            keyboard.add(row);
        }

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(keyboard);

        this.edit(chatId, messageId, "рџ“љ Р’С‹Р±РµСЂРёС‚Рµ Р±РёР»РµС‚:", markup);
    }

    private void startTicket(long chatId, int number, Integer messageId) {
        TicketService.Run run = this.tickets.start(chatId, number);

        if (run == null) {
            this.edit(chatId, messageId, "Р‘РёР»РµС‚ " + number + " РЅРµ РЅР°Р№РґРµРЅ.", null);
            return;
        }

        this.showQuestion(chatId, run, messageId);
    }

    private void showQuestion(long chatId, TicketService.Run run, Integer messageId) {
        Question question = run.current();

        StringBuilder text = new StringBuilder();
        text.append("рџ“љ Р‘РёР»РµС‚ ").append(run.ticket().number())
                .append(", РІРѕРїСЂРѕСЃ ").append(run.index() + 1)
                .append(" РёР· ").append(run.ticket().size()).append("\n\n");
        text.append(question.text()).append("\n\n");

        List<InlineKeyboardButton> row = new ArrayList<>();

        for (int i = 0; i < question.options().size(); i++) {
            text.append(i + 1).append(") ").append(question.options().get(i)).append("\n");

            InlineKeyboardButton button = new InlineKeyboardButton();
            button.setText(String.valueOf(i + 1));
            button.setCallbackData("answer_" + i);
            row.add(button);
        }

        if (question.imageUrl() != null) {
            text.append("\nрџ–ј РљР°СЂС‚РёРЅРєР°: ").append(question.imageUrl());
        }

        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();
        keyboard.add(row);

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(keyboard);

        this.edit(chatId, messageId, text.toString(), markup);
    }

    private void answerQuestion(long chatId, int option, Integer messageId) {
        TicketService.Run run = this.tickets.run(chatId);

        if (run == null || run.current() == null) {
            this.showTicketMenu(chatId, messageId);
            return;
        }

        Question question = run.current();
        boolean isCorrect = option == question.correctIndex();

        run.answer(isCorrect);

        StringBuilder text = new StringBuilder();

        if (isCorrect) {
            text.append("вњ… Р’РµСЂРЅРѕ!");
        } else {
            text.append("вќЊ РќРµРІРµСЂРЅРѕ. РџСЂР°РІРёР»СЊРЅС‹Р№ РѕС‚РІРµС‚: ")
                    .append(question.correctIndex() + 1).append(" вЂ” ")
                    .append(question.options().get(question.correctIndex()));
        }

        if (question.explanation() != null && !question.explanation().isBlank()) {
            text.append("\n\n").append(question.explanation());
        }

        this.edit(chatId, messageId, text.toString(), this.answeredQuestionKeyboard(run));
    }

    private void startDiscussion(long chatId, int questionIndex, String callbackQueryId) {
        AnswerCallbackQuery answer = new AnswerCallbackQuery();
        answer.setCallbackQueryId(callbackQueryId);
        try {
            execute(answer);
        } catch (Exception ignored) {
        }

        if (this.ai == null || !this.ai.isConfigured()) {
            this.send(chatId, "рџ¤– РР РЅРµРґРѕСЃС‚СѓРїРµРЅ: РЅРµ РЅР°СЃС‚СЂРѕРµРЅ РєР»СЋС‡.", null);
            return;
        }

        TicketService.Run run = this.tickets.run(chatId);

        if (run == null) {
            this.send(chatId, "рџ¤– Р‘РёР»РµС‚ СѓР¶Рµ Р·Р°РєСЂС‹С‚. РћС‚РєСЂРѕР№С‚Рµ /tickets Р·Р°РЅРѕРІРѕ.", null);
            return;
        }

        if (questionIndex < 0 || questionIndex >= run.ticket().size()) {
            this.send(chatId, "рџ¤– РўР°РєРѕРіРѕ РІРѕРїСЂРѕСЃР° РІ Р±РёР»РµС‚Рµ РЅРµС‚.", null);
            return;
        }

        Question question = run.ticket().questionAt(questionIndex);
        Discussion discussion = new Discussion(run.ticket().number(), questionIndex + 1, question);
        this.discussions.put(chatId, discussion);
        this.setState(chatId, BotState.DISCUSSING);

        StringBuilder text = new StringBuilder();
        text.append("рџ’¬ РћР±СЃСѓР¶РґР°РµРј Р±РёР»РµС‚ ").append(discussion.ticketNumber)
                .append(", РІРѕРїСЂРѕСЃ ").append(discussion.questionIndex).append("\n\n");
        text.append(question.text()).append("\n\n");

        for (int i = 0; i < question.options().size(); i++) {
            text.append(i + 1).append(") ").append(question.options().get(i)).append("\n");
        }

        text.append("\nвњ… РџСЂР°РІРёР»СЊРЅС‹Р№ РѕС‚РІРµС‚: ")
                .append(question.correctIndex() + 1).append(") ")
                .append(question.options().get(question.correctIndex()));

        text.append("\n\nРЎРїСЂР°С€РёРІР°Р№С‚Рµ вЂ” РѕС‚РІРµС‡Сѓ РїРѕ СЌС‚РѕРјСѓ РІРѕРїСЂРѕСЃСѓ.\nР’С‹С…РѕРґ: /cancel");

        this.sendWithCancelKeyboard(chatId, text.toString());

        if (question.imageUrl() != null && !question.imageUrl().isBlank()) {
            this.sendPhoto(chatId, question.imageUrl());
        }
    }

    private void continueDiscussion(long chatId, String text) {
        Discussion discussion = this.discussions.get(chatId);

        if (discussion == null) {
            this.setState(chatId, BotState.IDLE);
            this.send(chatId, "!РћР±СЃСѓР¶РґРµРЅРёРµ РїРѕС‚РµСЂСЏРЅРѕ. РћС‚РєСЂРѕР№С‚Рµ /tickets Р·Р°РЅРѕРІРѕ.", null);
            return;
        }

        if (isOfftopic(text)) {
            this.send(chatId, "РЇ РѕС‚РІРµС‡Р°СЋ С‚РѕР»СЊРєРѕ РЅР° РІРѕРїСЂРѕСЃС‹ РїСЂРѕ РџР”Р” Рё РІРѕР¶РґРµРЅРёРµ.", null);
            return;
        }

        Integer placeholder = this.send(chatId, "Р”СѓРјР°СЋвЂ¦", null);

        Question question = discussion.question;
        boolean sendImage = discussion.history.isEmpty();

        Thread worker = new Thread(() -> {
            try {
                String reply = this.ai.discuss(question, discussion.history, text, sendImage);
                discussion.history.add(text);
                discussion.history.add(reply);
                this.edit(chatId, placeholder, "рџ¤– " + reply, null);
            } catch (Exception error) {
                this.edit(chatId, placeholder, "рџ¤– РћС€РёР±РєР°: " + error.getMessage(), null);
            }
        });

        worker.setDaemon(true);
        worker.start();
    }

    private void startFreeChat(long chatId) {
        if (this.ai == null || !this.ai.isConfigured()) {
            this.send(chatId, "рџ¤– РР РЅРµРґРѕСЃС‚СѓРїРµРЅ: РЅРµ РЅР°СЃС‚СЂРѕРµРЅ РєР»СЋС‡.", null);
            return;
        }

        this.setState(chatId, BotState.AWAITING_QUESTION);
        this.freeChats.put(chatId, new java.util.ArrayList<>());

        this.sendWithCancelKeyboard(chatId,
                "рџ¤– РЎРїСЂР°С€РёРІР°Р№С‚Рµ С‡С‚Рѕ СѓРіРѕРґРЅРѕ РїСЂРѕ РџР”Р”, РІРѕР¶РґРµРЅРёРµ Рё Р°РІС‚РѕС€РєРѕР»Сѓ.\n"
                        + "Р’С‹С…РѕРґ: /cancel");
    }

    private void answerFreeQuestion(long chatId, String text, String photoBase64) {
        if (isOfftopic(text)) {
            this.send(chatId, "рџ¤– РЇ РѕС‚РІРµС‡Р°СЋ С‚РѕР»СЊРєРѕ РЅР° РІРѕРїСЂРѕСЃС‹ РїСЂРѕ РџР”Р” Рё РІРѕР¶РґРµРЅРёРµ.", null);
            return;
        }

        java.util.List<String> history = this.freeChats.computeIfAbsent(chatId, key -> new java.util.ArrayList<>());
        Integer placeholder = this.send(chatId, "рџ¤– Р”СѓРјР°СЋвЂ¦", null);

        Thread worker = new Thread(() -> {
            try {
                String reply = this.ai.freeChat(history, text, photoBase64);
                history.add(text);
                history.add(reply);
                this.edit(chatId, placeholder, "рџ¤– " + reply, null);
            } catch (Exception error) {
                this.edit(chatId, placeholder, "рџ¤– РћС€РёР±РєР°: " + error.getMessage(), null);
            }
        });

        worker.setDaemon(true);
        worker.start();
    }

    private void sendPhoto(long chatId, String photoUrl) {
        org.telegram.telegrambots.meta.api.methods.send.SendPhoto photo =
                new org.telegram.telegrambots.meta.api.methods.send.SendPhoto();
        photo.setChatId(chatId);
        photo.setPhoto(new org.telegram.telegrambots.meta.api.objects.InputFile(photoUrl));

        try {
            execute(photo);
        } catch (Exception error) {
            System.out.println("РќРµ СѓРґР°Р»РѕСЃСЊ РѕС‚РїСЂР°РІРёС‚СЊ РєР°СЂС‚РёРЅРєСѓ: " + error.getMessage());
        }
    }

    private InlineKeyboardMarkup answeredQuestionKeyboard(TicketService.Run run) {
        InlineKeyboardButton next = new InlineKeyboardButton();
        next.setText(run.finished() ? "рџ“Љ Р РµР·СѓР»СЊС‚Р°С‚" : "Р”Р°Р»РµРµ в–¶");
        next.setCallbackData("next");

        InlineKeyboardButton discuss = new InlineKeyboardButton();
        discuss.setText("рџ’¬ РћР±СЃСѓРґРёС‚СЊ СЃ РР");
        discuss.setCallbackData("ai_discuss_" + (run.index() - 1));

        List<InlineKeyboardButton> row = new ArrayList<>();
        row.add(next);
        row.add(discuss);

        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();
        keyboard.add(row);

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(keyboard);
        return markup;
    }

    private void nextQuestion(long chatId, Integer messageId) {
        TicketService.Run run = this.tickets.run(chatId);

        if (run == null) {
            this.showTicketMenu(chatId, messageId);
            return;
        }

        if (run.finished()) {
            this.showResult(chatId, run, messageId);
            return;
        }

        this.showQuestion(chatId, run, messageId);
    }

    private void showResult(long chatId, TicketService.Run run, Integer messageId) {
        int number = run.ticket().number();
        int total = run.ticket().size();
        int correct = run.correct();

        String verdict;

        if (correct == total) {
            verdict = "рџЏ† РРґРµР°Р»СЊРЅРѕ, РІСЃРµ РѕС‚РІРµС‚С‹ РІРµСЂРЅС‹Рµ!";
        } else if (correct * 100 / total >= 90) {
            verdict = "вњ… Р­РєР·Р°РјРµРЅ СЃРґР°РЅ.";
        } else {
            verdict = "рџ“– РЎС‚РѕРёС‚ РїРѕРІС‚РѕСЂРёС‚СЊ РјР°С‚РµСЂРёР°Р» Рё РїРѕРїСЂРѕР±РѕРІР°С‚СЊ РµС‰С‘.";
        }

        String text = "рџ“Љ Р‘РёР»РµС‚ " + number + "\n\n"
                + "РџСЂР°РІРёР»СЊРЅС‹С… РѕС‚РІРµС‚РѕРІ: " + correct + " РёР· " + total + "\n"
                + "РћС€РёР±РѕРє: " + run.wrong() + "\n\n"
                + verdict;

        InlineKeyboardButton again = new InlineKeyboardButton();
        again.setText("рџ”Ѓ Р—Р°РЅРѕРІРѕ");
        again.setCallbackData("again_" + number);

        InlineKeyboardButton menu = new InlineKeyboardButton();
        menu.setText("рџ“љ Рљ Р±РёР»РµС‚Р°Рј");
        menu.setCallbackData("tickets_menu");

        List<InlineKeyboardButton> row = new ArrayList<>();
        row.add(again);
        row.add(menu);

        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();
        keyboard.add(row);

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(keyboard);

        this.tickets.rememberResult(chatId, "Р‘РёР»РµС‚ " + number + ": " + correct + " РёР· " + total);
        this.tickets.finish(chatId);
        this.edit(chatId, messageId, text, markup);
    }

    private void showResult(long chatId, TicketService.Run run) {
        int number = run.ticket().number();
        int total = run.ticket().size();
        int correct = run.correct();

        String verdict;

        if (correct == total) {
            verdict = "рџЏ† РРґРµР°Р»СЊРЅРѕ, РІСЃРµ РѕС‚РІРµС‚С‹ РІРµСЂРЅС‹Рµ!";
        } else if (correct * 100 / total >= 90) {
            verdict = "вњ… Р­РєР·Р°РјРµРЅ СЃРґР°РЅ.";
        } else {
            verdict = "рџ“– РЎС‚РѕРёС‚ РїРѕРІС‚РѕСЂРёС‚СЊ РјР°С‚РµСЂРёР°Р» Рё РїРѕРїСЂРѕР±РѕРІР°С‚СЊ РµС‰С‘.";
        }

        String text = "рџ“Љ Р‘РёР»РµС‚ " + number + "\n\n"
                + "РџСЂР°РІРёР»СЊРЅС‹С… РѕС‚РІРµС‚РѕРІ: " + correct + " РёР· " + total + "\n"
                + "РћС€РёР±РѕРє: " + run.wrong() + "\n\n"
                + verdict;

        InlineKeyboardButton again = new InlineKeyboardButton();
        again.setText("рџ”Ѓ Р—Р°РЅРѕРІРѕ");
        again.setCallbackData("again_" + number);

        InlineKeyboardButton menu = new InlineKeyboardButton();
        menu.setText("рџ“љ Рљ Р±РёР»РµС‚Р°Рј");
        menu.setCallbackData("tickets_menu");

        List<InlineKeyboardButton> row = new ArrayList<>();
        row.add(again);
        row.add(menu);

        List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();
        keyboard.add(row);

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(keyboard);

        this.tickets.rememberResult(chatId, "Р‘РёР»РµС‚ " + number + ": " + correct + " РёР· " + total);
        this.tickets.finish(chatId);
        this.send(chatId, text, markup);
    }

    private Integer send(long chatId, String text, InlineKeyboardMarkup markup) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);

        if (markup != null) {
            message.setReplyMarkup(markup);
        }

        try {
            return this.execute(message).getMessageId();
        } catch (Exception error) {
            error.printStackTrace();
            return null;
        }
    }

    // Р›РёС‡РЅС‹Р№ РєР°Р±РёРЅРµС‚

    private void showProfile(long chatId) {
        StringBuilder text = new StringBuilder();
        text.append("рџ‘¤ Р›РёС‡РЅС‹Р№ РєР°Р±РёРЅРµС‚\n\n");

        String enrollment = this.findEnrollment(chatId);

        if (enrollment == null) {
            text.append("рџ“ќ Р—Р°СЏРІРєР° РЅР° РєСѓСЂСЃ: РЅРµ РїРѕРґР°РЅР°\nРћС‚РїСЂР°РІСЊС‚Рµ /completeForm\n\n");
        } else {
            text.append("рџ“ќ РђРЅРєРµС‚Р°: ").append(enrollment).append("\n\n");
        }

        List<String> bookings = this.findBookings(chatId);

        if (bookings.isEmpty()) {
            text.append("рџљ™ Р—Р°РїРёСЃРё РЅР° РІРѕР¶РґРµРЅРёРµ: РЅРµС‚\nР—Р°РїРёСЃР°С‚СЊСЃСЏ: /drive\n\n");
        } else {
            text.append("рџљ™ Р—Р°РїРёСЃРё РЅР° РІРѕР¶РґРµРЅРёРµ:\n");

            for (String booking : bookings) {
                text.append("вЂў ").append(booking).append("\n");
            }

            text.append("\n");
        }

        String result = this.tickets.lastResult(chatId);
        text.append("рџ“љ Р‘РёР»РµС‚С‹: ").append(result == null ? "РµС‰С‘ РЅРµ СЂРµС€Р°Р»Рё" : result);

        this.send(chatId, text.toString(), null);
    }

    private String findEnrollment(long chatId) {
        java.nio.file.Path path = java.nio.file.Path.of("students.txt");

        if (!java.nio.file.Files.exists(path)) {
            return null;
        }

        String marker = "[" + chatId + "]";

        try {
            List<String> lines = java.nio.file.Files.readAllLines(path, java.nio.charset.StandardCharsets.UTF_8);

            for (int i = lines.size() - 1; i >= 0; i--) {
                String line = lines.get(i).trim();

                if (!line.startsWith("[")) {
                    continue;
                }

                int end = line.indexOf(']');

                if (end < 0) {
                    continue;
                }

                String rest = line.substring(end + 1).trim();

                if (rest.startsWith(marker)) {
                    return rest.substring(marker.length()).trim();
                }
            }
        } catch (Exception ignored) {
        }

        return null;
    }

    private List<String> findBookings(long chatId) {
        List<String> result = new ArrayList<>();
        java.nio.file.Path path = java.nio.file.Path.of("appointments.txt");

        if (!java.nio.file.Files.exists(path)) {
            return result;
        }

        try {
            for (String line : java.nio.file.Files.readAllLines(path, java.nio.charset.StandardCharsets.UTF_8)) {
                String[] parts = line.split("\\] ", 2);

                if (parts.length == 2 && parts[0].replace("[", "").trim().equals(String.valueOf(chatId))) {
                    result.add(parts[1].trim());
                }
            }
        } catch (Exception ignored) {
        }

        return result;
    }

    private List<String> loadSlots() {
        try {
            return List.copyOf(java.nio.file.Files.readAllLines(java.nio.file.Path.of("slots.txt")));
        } catch (Exception error) {
            System.out.println("slots.txt РЅРµ РЅР°Р№РґРµРЅ вЂ” Р·Р°РїРёСЃСЊ РЅР° РІРѕР¶РґРµРЅРёРµ РЅРµРґРѕСЃС‚СѓРїРЅР°.");
            return List.of();
        }
    }

    private void handleDriveCommand(long chatId, int page, Integer messageId) {
        try {
            if (this.slots.isEmpty()) {
                this.send(chatId, "Р—Р°РїРёСЃСЊ РЅР° РІРѕР¶РґРµРЅРёРµ РІСЂРµРјРµРЅРЅРѕ РЅРµРґРѕСЃС‚СѓРїРЅР°.", null);
                return;
            }

            List<String> allSlots = this.slots;
            List<String> occupiedSlots = new ArrayList<>();
            List<String> myBookings = new ArrayList<>();
            
            if (java.nio.file.Files.exists(java.nio.file.Path.of("appointments.txt"))) {
                List<String> appointments = java.nio.file.Files.readAllLines(java.nio.file.Path.of("appointments.txt"));
                for (String app : appointments) {
                    String[] parts = app.split("\\] ", 2);
                    if (parts.length == 2) {
                        String bookedChatId = parts[0].replace("[", "").trim();
                        String bookedSlot = parts[1].trim();
                        occupiedSlots.add(bookedSlot);
                        if (bookedChatId.equals(String.valueOf(chatId))) myBookings.add(bookedSlot);
                    }
                }
            }

            java.util.Map<String, List<String>> slotsByDay = new java.util.LinkedHashMap<>();
            for (String slot : allSlots) {
                String cleanSlot = slot.trim();
                if (cleanSlot.isEmpty()) continue;
                String day = cleanSlot.split(" ")[0];
                slotsByDay.computeIfAbsent(day, k -> new ArrayList<>()).add(cleanSlot);
            }

            List<String> days = new ArrayList<>(slotsByDay.keySet());
            if (page < 0) page = 0;
            if (page >= days.size()) page = days.size() - 1;

            String currentDay = days.get(page);
            List<String> currentSlots = slotsByDay.get(currentDay);

            List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

            for (String slot : currentSlots) {
                if (occupiedSlots.contains(slot)) continue;
                InlineKeyboardButton button = new InlineKeyboardButton();
                button.setText("рџљ™ " + slot);
                button.setCallbackData("slot_" + slot);
                List<InlineKeyboardButton> row = new ArrayList<>();
                row.add(button);
                keyboard.add(row);
            }

            List<InlineKeyboardButton> navRow = new ArrayList<>();
            if (page > 0) {
                InlineKeyboardButton prev = new InlineKeyboardButton();
                prev.setText("<<");
                prev.setCallbackData("day_" + (page - 1));
                navRow.add(prev);
            }
            if (page < days.size() - 1) {
                InlineKeyboardButton next = new InlineKeyboardButton();
                next.setText(">>");
                next.setCallbackData("day_" + (page + 1));
                navRow.add(next);
            }
            if (!navRow.isEmpty()) keyboard.add(navRow);

            for (String mySlot : myBookings) {
                InlineKeyboardButton cancelButton = new InlineKeyboardButton();
                cancelButton.setText("вќЊ РћС‚РєР°Р·Р°С‚СЊСЃСЏ РѕС‚ " + mySlot);
                cancelButton.setCallbackData("cancel_" + mySlot);
                List<InlineKeyboardButton> row = new ArrayList<>();
                row.add(cancelButton);
                keyboard.add(row);
            }

            List<InlineKeyboardButton> menuRow = new ArrayList<>();
            InlineKeyboardButton menuButton = new InlineKeyboardButton();
            menuButton.setText("рџЏ  Р’ РјРµРЅСЋ");
            menuButton.setCallbackData("main_menu");
            menuRow.add(menuButton);
            keyboard.add(menuRow);

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            markup.setKeyboard(keyboard);

            String text = "рџ“… *" + currentDay + "*\nР’С‹Р±РµСЂРёС‚Рµ СѓРґРѕР±РЅРѕРµ РІСЂРµРјСЏ:";
            if (!myBookings.isEmpty()) text += "\n\nрџ“Њ *Р’Р°С€Рё Р·Р°РїРёСЃРё:*\n" + String.join("\n", myBookings);

            if (messageId != null) {
                EditMessageText editMessage = new EditMessageText();
                editMessage.setChatId(chatId);
                editMessage.setMessageId(messageId);
                editMessage.setText(text);
                editMessage.setParseMode("Markdown");
                editMessage.setReplyMarkup(markup);
                execute(editMessage);
            } else {
                SendMessage message = new SendMessage();
                message.setChatId(chatId);
                message.setText(text);
                message.setParseMode("Markdown");
                message.setReplyMarkup(markup);
                execute(message);
            }

        } catch (Exception e) {
            ui.sendMessage("РЎРІРѕР±РѕРґРЅС‹С… РѕРєРѕС€РµРє РїРѕРєР° РЅРµС‚.");
            e.printStackTrace();
        }
    }

    @Override
    public String getBotUsername() {
        return "a_unique_driving_school_bot";
    }

    @Override
    public String getBotToken() {
        return token;
    }

    public long getAdminId() {
        return adminId;
    }

    private String downloadPhoto(org.telegram.telegrambots.meta.api.objects.Message message) {
        try {
            java.util.List<org.telegram.telegrambots.meta.api.objects.PhotoSize> sizes = message.getPhoto();
            org.telegram.telegrambots.meta.api.objects.PhotoSize largest = sizes.get(sizes.size() - 1);

            org.telegram.telegrambots.meta.api.methods.GetFile getFile =
                    new org.telegram.telegrambots.meta.api.methods.GetFile();
            getFile.setFileId(largest.getFileId());

            org.telegram.telegrambots.meta.api.objects.File file = this.execute(getFile);
            String url = "https://api.telegram.org/file/bot" + this.token + "/" + file.getFilePath();

            java.net.http.HttpResponse<byte[]> response = java.net.http.HttpClient.newHttpClient().send(
                    java.net.http.HttpRequest.newBuilder().uri(java.net.URI.create(url)).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofByteArray());

            if (response.statusCode() != 200) {
                return null;
            }

            return "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(response.body());
        } catch (Exception error) {
            System.out.println("РќРµ СѓРґР°Р»РѕСЃСЊ СЃРєР°С‡Р°С‚СЊ С„РѕС‚Рѕ: " + error.getMessage());
            return null;
        }
    }
}
