package ru.nechaev.edt.whitespacetrimmer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SubsystemContentSorter
{

    private static final Pattern CONTENT_LINE = Pattern.compile("^\\s*<content>(.*)</content>\\s*$");

    private static final Pattern CONFLICT_MARKER = Pattern.compile("^(<{7}|>{7}|={7})", Pattern.MULTILINE);

    private SubsystemContentSorter()
    {
    }

    private record Item(String key, String line) {
    }

    /** Возвращает новый текст или null, если менять нечего. */
    public static String sort(String text)
    {
        if (text == null || !text.contains("<mdclass:Subsystem") || CONFLICT_MARKER.matcher(text).find())
        {
            return null;
        }

        List<String> lines = splitKeepEnds(text);
        List<String> result = new ArrayList<>(lines.size());
        List<Item> block = new ArrayList<>();
        boolean changed = false;

        for (String line : lines)
        {
            String key = contentKey(line);
            if (key != null)
            {
                block.add(new Item(key, line));
                continue;
            }
            changed |= flush(block, result);
            result.add(line);
        }
        changed |= flush(block, result);

        return changed ? String.join("", result) : null;
    }

    private static boolean flush(List<Item> block, List<String> out)
    {
        if (block.isEmpty())
        {
            return false;
        }

        boolean allTerminated = block.stream().allMatch(i -> i.line().endsWith("\n"));

        List<Item> sorted = new ArrayList<>(block);
        if (allTerminated)
        {
            sorted.sort((a, b) -> {
                int c = a.key().compareToIgnoreCase(b.key());
                return c != 0 ? c : a.key().compareTo(b.key());
            });
        }

        boolean changed = !sorted.equals(block);
        for (Item item : sorted)
        {
            out.add(item.line());
        }
        block.clear();
        return changed;
    }

    private static String contentKey(String line)
    {
        String bare = line.replaceAll("[\\r\\n]+$", "");
        Matcher m = CONTENT_LINE.matcher(bare);
        return m.matches() ? m.group(1).trim() : null;
    }

    private static List<String> splitKeepEnds(String text)
    {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++)
        {
            if (text.charAt(i) == '\n')
            {
                lines.add(text.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < text.length())
        {
            lines.add(text.substring(start));
        }
        return lines;
    }
}
