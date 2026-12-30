package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.logiclib.paper.LogicText;
import com.cosmiclogic.stashradar.paper.StashRadarStock.Ask;
import com.cosmiclogic.stashradar.paper.StashRadarStock.Kind;
import com.cosmiclogic.stashradar.paper.StashRadarStock.Sort;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * The chat answer to "/find list" (1.11.0): everything stored nearby, a page at a time. Each line, the page buttons and
 * the orders can be clicked, so players need no mod.
 */
final class StockList {

    private StockList() {
    }

    /** The lines under the first one. */
    static List<BaseComponent> lines(FileConfiguration config, StashRadarStock stock, Ask ask) {
        List<BaseComponent> out = new ArrayList<BaseComponent>();
        if (stock.slots > 0) {
            out.add(text((stock.percent() < 10 ? " &6" : " &7") + config.getString("messages.stock-room", "{free} of {slots} slots are free ({percent}%)")
                    .replace("{free}", StashRadarStock.number(stock.free)).replace("{slots}", StashRadarStock.number(stock.slots))
                    .replace("{percent}", String.valueOf(stock.percent())), null));
        }
        List<Kind> all = stock.list(ask.text, ask.sort);
        if (all.isEmpty()) {
            out.add(text(" " + (ask.text.isEmpty() ? config.getString("messages.stock-empty", "&7Nothing is stored here.")
                    : config.getString("messages.stock-none", "&7Nothing with &f{text} &7in its name.").replace("{text}", ask.text.replace("&", ""))), null));
            return out;
        }
        for (Kind k : StashRadarStock.page(all, ask.page)) {
            out.add(text(" &f" + StashRadarStock.number(k.count) + " " + k.name + " &7" + StashRadarStock.places(k.places),
                    "/find " + k.id.substring(k.id.indexOf(':') + 1) + " " + stock.range));
        }
        int pages = StashRadarStock.pages(all.size());
        int page = Math.max(1, Math.min(ask.page, pages));
        BaseComponent bar = text(" ", null);
        if (pages > 1) {
            bar.addExtra(page > 1 ? text("&b[<]", ask.command(page - 1, ask.sort)) : text("&8[<]", null));
            bar.addExtra(text(" &f" + page + "/" + pages + " ", null));
            bar.addExtra(page < pages ? text("&b[>]", ask.command(page + 1, ask.sort)) : text("&8[>]", null));
            bar.addExtra(text("  ", null));
        }
        for (Sort s : Sort.values()) {
            String label = s == Sort.COUNT ? "[Most]" : s == Sort.NAME ? "[A-Z]" : "[Most places]";
            bar.addExtra(s == ask.sort ? text("&8" + label + " ", null) : text("&b" + label + " ", ask.command(1, s)));
        }
        out.add(bar);
        out.add(text(" " + config.getString("messages.stock-tip", "&8Click an item to light up where it is."), null));
        return out;
    }

    /** Colored text; with a command it can be clicked. */
    private static BaseComponent text(String colored, String command) {
        TextComponent c = new TextComponent();
        for (BaseComponent part : TextComponent.fromLegacyText(LogicText.color(colored))) {
            c.addExtra(part);
        }
        if (command != null) {
            c.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
        }
        return c;
    }
}
