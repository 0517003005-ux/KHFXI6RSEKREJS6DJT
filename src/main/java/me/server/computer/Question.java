package me.server.computer;

import java.util.List;

/** One task on the computer: some text to read, a question, and up to four answers (one is right). */
record Question(String title, List<String> lines, String prompt, List<String> options, int correct) {}
