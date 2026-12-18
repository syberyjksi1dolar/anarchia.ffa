package com.example.mymod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.component.ItemLore;

/**
 * Opisy przedmiotów widoczne po najechaniu kursorem (w ekwipunku, w zakładkach i w skrzyniach):
 * co robi przedmiot, jak go użyć i ile wynosi cooldown. Każdy opis to {co robi, jak użyć, uwagi}.
 * Opis dokładamy w ModItems.register jako domyślny składnik LORE przedmiotu.
 */
public final class Opisy {
	private static final int WIDTH = 40;
	private static final Map<String, String[]> OPISY = new HashMap<>();
	/** Nowy styl opisu (jak na serwerze): {skąd przedmiot, opis ze znacznikami kolorów}. Bez cooldownów. */
	private static final Map<String, String[]> NOWE = new HashMap<>();
	private static final Map<String, String[]> LISTY = new HashMap<>();
	/** Kolory nazw przedmiotów (RGB) wg zrzutów i specyfikacji z serwera. */
	private static final Map<String, Integer> KOLORY = new HashMap<>();

	/** Kolor nazwy przedmiotu albo null (domyślny). */
	public static Integer nameColor(String id) {
		return KOLORY.get(id);
	}

	private Opisy() {
	}

	private static void put(String id, String co, String uzycie, String uwagi) {
		OPISY.put(id, new String[] { co, uzycie, uwagi });
	}

	/**
	 * Opis w nowym stylu: zdanie o pochodzeniu (białe), pusta linia i opis działania.
	 * W opisie kolory zaznaczasz znacznikami: &lt;g&gt;zielony&lt;/&gt;, &lt;r&gt;czerwony&lt;/&gt;, &lt;b&gt;niebieski&lt;/&gt;, &lt;y&gt;żółty&lt;/&gt;.
	 */
	private static void nowy(String id, String skad, String opis) {
		NOWE.put(id, new String[] { skad, opis });
	}

	/** Opis w stylu "lista": każda podana linia to osobny wiersz (szary, znaczniki kolorów jak wyżej, &lt;w&gt; = biały). */
	private static void lista(String id, String... linie) {
		LISTY.put(id, linie);
	}

	private static ItemLore nowyLore(String[] o) {
		List<Component> lines = new ArrayList<>();
		wrapColored(lines, "Jest to przedmiot zdobyty podczas " + o[0] + "!", ChatFormatting.WHITE);
		lines.add(Component.literal(" "));
		wrapColored(lines, o[1], ChatFormatting.WHITE);
		return new ItemLore(lines);
	}

	/** Zawija tekst ze znacznikami kolorów (szerokość liczona bez znaczników). */
	private static MutableComponent startLine(String prefix) {
		MutableComponent c = Component.empty();
		if (!prefix.isEmpty()) {
			c.append(Component.literal(prefix).withStyle(ChatFormatting.GRAY).withStyle(st -> st.withItalic(false)));
		}
		return c;
	}

	private static void wrapColored(List<Component> out, String text, ChatFormatting base) {
		wrapColored(out, text, base, "");
	}

	private static void wrapColored(List<Component> out, String text, ChatFormatting base, String prefix) {
		MutableComponent cur = startLine(prefix);
		int len = prefix.length();
		ChatFormatting color = base;
		for (String word : text.split(" ")) {
			// kolor obowiązuje od znacznika otwierającego do zamykającego (słowa mogą go przenosić)
			StringBuilder plain = new StringBuilder();
			java.util.List<Object[]> parts = new ArrayList<>();
			String w = word;
			StringBuilder seg = new StringBuilder();
			ChatFormatting segColor = color;
			int i = 0;
			while (i < w.length()) {
				if (w.startsWith("</>", i)) {
					if (seg.length() > 0) {
						parts.add(new Object[] { seg.toString(), segColor });
						seg.setLength(0);
					}
					color = base;
					segColor = color;
					i += 3;
				} else if (w.charAt(i) == '<' && i + 2 < w.length() && w.charAt(i + 2) == '>') {
					if (seg.length() > 0) {
						parts.add(new Object[] { seg.toString(), segColor });
						seg.setLength(0);
					}
					color = switch (w.charAt(i + 1)) {
						case 'g' -> ChatFormatting.GREEN;
						case 'r' -> ChatFormatting.RED;
						case 'b' -> ChatFormatting.AQUA;
						case 'y' -> ChatFormatting.YELLOW;
						case 'w' -> ChatFormatting.WHITE;
						case 'm' -> ChatFormatting.LIGHT_PURPLE;
						case 'a' -> ChatFormatting.AQUA;
						default -> base;
					};
					segColor = color;
					i += 3;
				} else {
					seg.append(w.charAt(i));
					plain.append(w.charAt(i));
					i++;
				}
			}
			if (seg.length() > 0) {
				parts.add(new Object[] { seg.toString(), segColor });
			}
			if (len > prefix.length() && len + 1 + plain.length() > WIDTH) {
				out.add(cur);
				cur = startLine(prefix);
				len = prefix.length();
			}
			if (len > prefix.length()) {
				cur.append(Component.literal(" ").withStyle(ChatFormatting.WHITE).withStyle(st -> st.withItalic(false)));
				len++;
			}
			for (Object[] p : parts) {
				cur.append(Component.literal((String) p[0]).withStyle((ChatFormatting) p[1]).withStyle(st -> st.withItalic(false)));
			}
			len += plain.length();
		}
		if (len > prefix.length()) {
			out.add(cur);
		}
	}

	/** Opis przedmiotu o danym id (np. "kosa") albo null, gdy nie ma. */
	public static ItemLore lore(String id) {
		String[] li = LISTY.get(id);
		if (li != null) {
			List<Component> lines = new ArrayList<>();
			for (String l : li) {
				if (l.isBlank()) {
					lines.add(Component.literal(" "));
				} else {
					if (l.startsWith("» ")) {
						wrapColored(lines, l.substring(2), ChatFormatting.GRAY, "» ");
					} else {
						wrapColored(lines, l, ChatFormatting.GRAY);
					}
				}
			}
			return new ItemLore(lines);
		}
		String[] nw = NOWE.get(id);
		if (nw != null) {
			return nowyLore(nw);
		}
		String[] o = OPISY.get(id);
		if (o == null) {
			o = fallback(id);
		}
		if (o == null) {
			return null;
		}
		List<Component> lines = new ArrayList<>();
		wrap(lines, "Co robi: ", ChatFormatting.GOLD, o[0]);
		wrap(lines, "Użycie: ", ChatFormatting.GREEN, o[1]);
		if (o[2] != null && !o[2].isEmpty()) {
			wrap(lines, "Uwagi: ", ChatFormatting.AQUA, o[2]);
		}
		return new ItemLore(lines);
	}

	private static void wrap(List<Component> out, String label, ChatFormatting color, String text) {
		String[] words = text.split(" ");
		StringBuilder cur = new StringBuilder();
		boolean first = true;
		for (String w : words) {
			if (cur.length() > 0 && cur.length() + 1 + w.length() > WIDTH) {
				out.add(line(first ? label : "", color, cur.toString()));
				first = false;
				cur.setLength(0);
			}
			if (cur.length() > 0) {
				cur.append(' ');
			}
			cur.append(w);
		}
		if (cur.length() > 0) {
			out.add(line(first ? label : "", color, cur.toString()));
		}
	}

	private static Component line(String label, ChatFormatting color, String text) {
		MutableComponent c = Component.literal(label).withStyle(color).withStyle(s -> s.withItalic(false));
		c.append(Component.literal(text).withStyle(ChatFormatting.GRAY).withStyle(s -> s.withItalic(false)));
		return c;
	}

	/** Opisy zbiorcze: kostiumy (4 części), skrzynie, klucze, księgi, rangi. */
	private static String[] fallback(String id) {
		if (id.startsWith("skrzynia_")) {
			return new String[] { "Skrzynia z losową nagrodą. Nagrody możesz obejrzeć w podglądzie.",
					"Postaw skrzynię i kliknij ją prawym przyciskiem. Do otwarcia potrzebny jest klucz tego samego rodzaju.",
					"Skrzyni nie da się zniszczyć. Klucze wypadają z zabitych bytów." };
		}
		if (id.startsWith("klucz_")) {
			return new String[] { "Klucz do skrzyni tego samego rodzaju.",
					"Kliknij prawym przyciskiem skrzynię i wybierz otwarcie. Klucz zużywa się przy otwarciu.",
					"Wypada z zabitych bytów, a rangi dają je codziennie (/klucze)." };
		}
		if (id.startsWith("ranga_")) {
			String r = id.substring(6).toUpperCase(java.util.Locale.ROOT);
			return new String[] { "Nadaje ci rangę " + r + ". Na środku ekranu wszystkich graczy pojawi się napis, że ją odebrałeś.",
					"Prawy klik.", "Przedmiot się zużywa. Nie da się odebrać tej samej rangi dwa razy." };
		}
		return null;
	}

	private static void kostium(String prefix, String nazwa, String efekty, String uzycie) {
		String czesc = "Część kostiumu: " + nazwa + ". Kostium to jeden przedmiot: załóż KLATĘ, a głowa, spodnie i buty ubiorą się same.";
		put(prefix + "_klata", "Kostium: " + nazwa + ". " + efekty, uzycie,
				"Załóż na klatę. Reszta ubiera się sama. Niezniszczalny.");
		put(prefix + "_helm", czesc, "Załóż klatę kostiumu.", "Niezniszczalny.");
		put(prefix + "_spodnie", czesc, "Załóż klatę kostiumu.", "Niezniszczalny.");
		put(prefix + "_buty", czesc, "Załóż klatę kostiumu.", "Niezniszczalny.");
	}

	private static void ksiega(String id, String nazwa, String co, String naCo) {
		put("ksiega_" + id, "Księga zaklęcia " + nazwa + ". " + co,
				"Weź księgę w jedną rękę, a " + naCo + " w drugą i kliknij prawym przyciskiem.",
				"Zaklęcie zapisuje się w opisie przedmiotu. Księgi dają się zdobyć z zabitych bytów.");
	}

	static {
		// ===== Eventówki =====
		put("chydro_klatka", "Strzela kulą ognistą (bez wybuchu). Tam, gdzie trafi, powstaje klatka z koralowca 6 x 9 na 15 s.",
				"Prawy klik.", "Nieskończony. Cooldown 1 min. W środku niszczyć możesz tylko ty.");
		put("siekiera_grincha", "Po uderzeniu zabiera 30% maksymalnego HP trafionego i uderza w niego piorun.",
				"Uderz przeciwnika.", "Cooldown 50 s (w tym czasie bije normalnie).");
		put("wodny_trojzab", "Prawy klik: torpeda jak Riptide, ale bez wody. Shift + prawy klik: wystrzał trójzębu, który po trafieniu woła piorun, zadaje 10 HP i podpala wszystko w promieniu 5 bloków.",
				"Prawy klik albo Shift + prawy klik.", "Nieskończony. Cooldown: torpeda 2 s, wystrzał 2 min.");
		put("platek_sniegu", "Uderzony byt zamarza na 3 s (nie rusza się ani nie skacze).",
				"Uderz przeciwnika.", "Cooldown 10 s. Zużywalny: przy użyciu ubywa 1 sztuka.");
		put("czerwony_balon", "Unosi cię w górę na 10 s (Lewitacja II), a potem opadasz miękko (nie giniesz od upadku).",
				"Prawy klik.", "Cooldown 30 s. Zużywalny: przy użyciu ubywa 1 sztuka.");
		put("parasol", "Odpycha wszystkie byty w promieniu 6 bloków (poza tobą).",
				"Prawy klik.", "Cooldown 10 s. Zużywalny: przy użyciu ubywa 1 sztuka.");
		put("serce", "Uderzony byt dostaje Spowolnienie i Ślepotę na 6 s.",
				"Uderz przeciwnika.", "Cooldown 10 s. Zużywalny: przy użyciu ubywa 1 sztuka.");
		put("excalibur", "Miecz z Ostrością 7 (+4 obrażeń) i dodatkowymi +58% obrażeń.",
				"Trzymaj w ręce i walcz.", "Można go ulepszyć przedmiotem Zmianki.");
		put("totem_ulaskawienia", "Gdy umierasz, nie tracisz przedmiotów (wracają po odrodzeniu). Totem się zużywa.",
				"Trzymaj w lewej ręce.", "Giniesz normalnie, tylko przedmioty zostają.");
		put("rozdzka_iluzjonisty", "Prawy klik: szczęki Evokera na polu 7 bloków długości i 3 szerokości przed tobą (każda 5 serc). Lewy klik: niewidzialność 5 s, klon biegnący prosto 5 s, a przez 30 s +2 serca i Szybkość II.",
				"Lewy albo prawy klik.", "Cooldown: prawy 10 s, lewy 40 s.");
		put("blok_widmo", "Po postawieniu od razu znika i zadaje 10 HP bytom w promieniu 5 bloków.",
				"Postaw blok.", "Cooldown 2 min.");
		put("wzmocniona_elytra", "Elytra z licznikiem 0-100%. Im dłużej lecisz, tym szybciej się ładuje. Przy 100% wlecenie w byta zadaje mu 10 HP.",
				"Załóż na klatę i leć.", "Licznik zeruje się po lądowaniu.");
		put("sakiewka", "Ma 54 miejsca. Po zabiciu bytu jego przedmioty trafiają do sakiewki (wystarczy mieć ją w ekwipunku).",
				"Prawy klik otwiera. Shift + prawy klik wysypuje wszystko na ziemię.", "");
		put("krew_wampira", "Leczy do pełna.",
				"Prawy klik (tylko gdy nie masz pełnego HP).", "Zużywalna. Cooldown 10 s.");
		put("zupka_wampira", "Leczy do pełna.",
				"Prawy klik (tylko gdy nie masz pełnego HP).", "Zużywalna. Cooldown 10 s.");
		put("pet_aniolek", "Pet: +2 serca.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("pet_pudzianek", "Pet: +2 dodatkowych obrażeń.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("pet_pedziwiatr", "Pet: stała Szybkość II.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("pet_pancernik", "Pet: +10% obrony od wszystkich obrażeń.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("pet_glodomorek", "Pet: nigdy nie stajesz się głodny.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("pet_skalniaczek", "Pet: -50% obrażeń od dripstone.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("pet_biznesmenik", "Pet: podwaja drop z surowców (rud) i Szybkość II.",
				"Prawy klik przywołuje peta (znika z ekwipunku).", "Zdjęcie: /zdejmijpeta. Tylko 1 pet naraz.");
		put("cudowna_latarnia", "Po postawieniu dostajesz Siłę II (10 s), Odporność II (20 s) i Regenerację I (20 s).",
				"Postaw blok.", "Latarnia znika po 20 s.");
		put("bomba_maksima", "Wysadza obszar 5 x 5 i 3 bloki w dół od klikniętego bloku.",
				"Prawy klik w blok.", "Zużywalna, bez cooldownu.");
		put("wampirze_jablko", "Siła II na 2 s i 5 dodatkowych serc (żółtych) do 1 minuty.",
				"Zjedz.", "");
		put("wedka_nielota", "Wędka bez wytrzymałości. Złapany byt nie może latać ani używać elytry, dopóki jest na haczyku.",
				"Zarzuć wędkę na byt.", "Zakaz trwa jeszcze 5 s po uwolnieniu.");
		put("jajko_zmutowanego_creepera", "Przywołuje creepera, który nie niszczy bloków, a każdemu w pobliżu zadaje 50% jego maksymalnego HP.",
				"Prawy klik.", "Zużywalne.");
		// --- Specyfikacja eventówek (Walentynki 2026 ... Szkolne 2026): nazwy i opisy 1:1 ze screenów ---
		int mg = 0xFF55FF, aq = 0x55FFFF, rd = 0xFF5555, gr = 0x55FF55;
		KOLORY.put("rog_jednorozca", mg);
		KOLORY.put("cudowna_latarnia", mg);
		KOLORY.put("wodny_trojzab", aq);
		KOLORY.put("chydro_klatka", aq);
		KOLORY.put("balonik_z_helem", aq);
		KOLORY.put("blok_widmo", rd);
		KOLORY.put("zupka_wampira", rd);
		KOLORY.put("wampirze_jablko", rd);
		KOLORY.put("totem_ulaskawienia", mg);
		KOLORY.put("splesniala_kanapka", gr);
		KOLORY.put("zatruty_olowek", gr);
		KOLORY.put("rozdzka_iluzjonisty", mg);
		KOLORY.put("wata_cukrowa", aq);
		KOLORY.put("lopata_grincha", gr);
		KOLORY.put("cieple_mleko", 0x5555FF);
		KOLORY.put("roza_kupidyna", rd);
		KOLORY.put("zatruty_trunek", 0x00AA00);
		KOLORY.put("boski_topor", aq);
		KOLORY.put("jajko_zmutowanego_creepera", gr);
		KOLORY.put("wzmocniona_elytra", 0xAA00AA);
		KOLORY.put("turbo_trap", gr);
		KOLORY.put("piernik", 0xFFAA00);
		KOLORY.put("arcus_magnus", gr);
		KOLORY.put("rozgotowana_kukurydza", gr);
		KOLORY.put("parasol", 0xFFFF55);
		KOLORY.put("excalibur", 0xFFFF55);
		KOLORY.put("wedka_nielota", 0xAA00AA);
		KOLORY.put("kostka_rubika", 0xFFFF55);
		KOLORY.put("lizak", 0xFF55FF);
		KOLORY.put("marchewkowa_kusza", 0xFFAA00);
		KOLORY.put("kroliczy_miecz", 0x00AAAA);
		KOLORY.put("siekiera_grincha", 0x00AA00);
		KOLORY.put("wedka_gwardiana", 0x00AAAA);
		KOLORY.put("marchewkowy_miecz", 0xFFAA00);
		KOLORY.put("luk_kupidyna", 0xAA0000);
		KOLORY.put("sakiewka", gr);
		KOLORY.put("dynamit", 0xAA0000);
		KOLORY.put("bomba_maksima", 0xAA00AA);
		KOLORY.put("ksiega_wampiryzmu", 0xFFFF55);
		KOLORY.put("ksiega_ulaskawienia", 0xFFFF55);
		KOLORY.put("anarchia_korona", 0xFFAA00);
		KOLORY.put("serce", 0xAA00AA);
		KOLORY.put("piekielny_miecz", rd);
		KOLORY.put("smoczy_miecz", mg);
		KOLORY.put("ender_rozszerzenie", 0xAA00AA);

		lista("ksiega_wampiryzmu", "Wampiryzm I", " ", "<g>Zaklęcie specjalne!</>",
				"Może zostać nałożony na <g>miecz</>!", "Masz szansę na odzyskanie części zdrowia z zadanych <r>obrażeń</>!");
		lista("ksiega_ulaskawienia", "Ułaskawienie I", " ", "<g>Zaklęcie specjalne!</>",
				"Może zostać nałożony na <g>uzbrojenie</>", "Przedmiot z tym zaklęciem nie zniknie po śmierci");
		lista("anarchia_korona", "<y>Ten przedmiot jest wyjątkowy!</>",
				"» Na serwerze znajdują się tylko jedna taka korona! Która nigdy nie zostanie zniszczona.", " ",
				"» <y>Zalety przedmiotu:</>", "<w>Stałe efekty:</>", "<w>- Szybkość II</>", "<w>- Odporność na ogień I</>",
				"<w>- Siła II</>", "<w>- Odporność III</>", "<w>- Szczęście I</>");
		lista("serce", "» Jest to przedmiot z: <w>eventu walentynkowego (2026)</>", " ",
				"» Uderz nim w przeciwnika, aby złamać jego <m>serduszko</>!");
		lista("piekielny_miecz", "» Po uderzeniu przeciwnika podpalasz go <r>piekielnym ogniem</>, który ignoruje <w>odporności na ogień</>!");
		lista("smoczy_miecz", "» Posiada on możliwość strzelania <m>perłami kresu</>");
		lista("ender_rozszerzenie", "» Pozwala rozszerzyć enderchesta o <m>dodatkowe 9 slotów</>!", " ",
				"» <r>Uwaga!</> Maksymalnie możesz <w>rozszerzyć enderchesta</> tylko o trzy dodatkowe linie!");

		lista("siekiera_grincha", "» Jest to przedmiot z: <w>eventu świątecznego (2023)</>", " ",
				"» Po <g>uderzeniu</> strzela piorun w przeciwnika zabierając mu <r>30%</> jego życia! <w>Umiejętność</> działa raz na 1 minutę.");
		lista("wedka_gwardiana", "» Jest to przedmiot zdobyty podczas <w>Wydarzenia Wakacyjnego 2026!</>", " ",
				"» Zarzuć wędkę, aby wystawić <a>Strażnika Głębin</>, który w promieniu <a>6 kratek</> nakłada na wrogów <w>zmęczenie kopania II</>.", " ",
				"» Strażnik trzyma się żyłki, więc musisz cały czas trzymać wędkę w ręce, inaczej efekt zniknie.",
				"» Da się go zabić, ale efekt trwa jeszcze <w>3 sekundy</>.");
		lista("marchewkowy_miecz", "» Dzięki niemu możesz <a>zamrozić</> przeciwnika po <r>uderzeniu</> na <g>sekundę</>!", " ",
				"» Przedmiot z <y>EVENTU WIELKANOCNEGO!</>");
		lista("luk_kupidyna", " ", "<m>Specjalny przedmiot!</>", "Masz szansę, że trafiony przez Ciebie gracz zostanie <m>oślepiony</>!");
		lista("sakiewka", "» Posiadając ten przedmiot w ekwipunku po <r>zabiciu</> dowolnego <w>gracza</> jego przedmioty trafiają do twojej <g>sakiewki</>!");
		KOLORY.put("kosa", 0xFFFFFF);
		lista("kosa", "» Jest to przedmiot zdobyty podczas <w>Wydarzenia Halloweenowego 2026!</>", " ",
				"» Uderz gracza, a oboje trafiacie do <m>innego wymiaru</> na 12 sekund. Inni gracze znikają, a ty dostajesz <a>szybkość</>, <y>pośpiech</> i <m>regenerację</>!");
		lista("dynamit", "» Ten przedmiot umożliwi tobie zniszczenie skały macierzystej! Wystarczy kliknąć tylko <r>prawy</> przycisk!");
		lista("bomba_maksima", "» Po wystrzeleniu wybucha w okolicy i niszczy każdy możliwy blok oprócz <w>skały macierzystej</>!");

		lista("rozgotowana_kukurydza", "» Jest to przedmiot zdobyty z <w>wydarzenia wakacyjnego 2024</>", " ",
				"» Wystrzeliwuje magiczny pocisk, który niszczy zbroję oraz zadaje obrażenia w miejscu wybuchu.");
		lista("parasol", "» Jest to przedmiot zdobyty z <w>wydarzenia wakacyjnego 2024</>", " ",
				"» Po użyciu tego przedmiotu odrzucasz wszystkich przeciwników w okolicy!");
		lista("wedka_nielota", "» Wędka nielota była do zdobycia <w>w 2024 roku</> podczas <g>dnia dziecka</>", " ",
				"» Po złapaniu gracza na haczyk nie może on odlecieć <m>elytrą</>!");
		lista("kostka_rubika", "» Kostka rubika była do zdobycia w 2024 roku podczas <g>dnia dziecka</>", " ",
				"» Uderz gracza, aby jego ekwipunek został <w>przemieszany</>!");
		lista("lizak", "Przedmiot zdobyty w <w>dzień dziecka</>!", "» Trzymaj go w ręce aby otrzymywać:", "<w>- Efekt SIŁY 1</>");
		lista("marchewkowa_kusza", "» Jest to przedmiot z <w>wielkanocnego wydarzenia z</> <y>2024 roku</>!", " ",
				"» Ta <g>niezwykła</> kusza zapewnia ci zdumiewającą zdolność przyciągania do siebie <y>graczy</>, tworząc zupełnie nowe możliwości eksploracji i walki!");
		lista("kroliczy_miecz", "» Jest to przedmiot z <w>wydarzenia wielkanocnego z 2024 roku</>", " ",
				"» Po uderzeniu przeciwnika blokuje możliwość skakania na 4 sekundy!");

		lista("zatruty_trunek", "» Jest to przedmiot zdobyty podczas <w>wydarzenia pirackiego 2026!</>", " ",
				"» Po rzuceniu na ziemię, uwalnia <y>mgiełkę</>, która nakłada <g>truciznę</> <w>i spowolnienie</> na pobliskich graczy przez <r>kilkadziesiąt</> sekund.");
		lista("boski_topor", "» Jest to przedmiot z: <w>specjalnego wydarzenia (2025)</>", " ",
				"» Po <w>kliknięciu</> prawym przyciskiem aktywujesz <y>potężną falę uderzeniową</>, która zapewnia Tobie <r>nieśmiertelność</>!");
		lista("jajko_zmutowanego_creepera", "» Jest to przedmiot zdobyty podczas <w>specjalnego wydarzenia marcowego 2025!</>", " ",
				"» Prawym kliknięciem w jajko przywołujesz <w>potężnego creepera, który po</> <r>wybuchu</> zadaje <y>ogromne</> obrażenia.");
		lista("wzmocniona_elytra", "» Jest to przedmiot zdobyty podczas <w>Wielkanocnego Wydarzenia 2025!</>", " ",
				"» Po naładowaniu elytry do <w>100%</>, zyskujesz <r>potężną moc</>, która przy uderzeniu w ziemię uwolni się, oddziałując na pobliskich graczy!");
		lista("turbo_trap", "» Jest to przedmiot zdobyty podczas <w>Wielkanocnego Wydarzenia 2025!</>", " ",
				"» Podczas wystrzelenia Turbotrapu <w>budujesz prostą pułapkę</> w miejscu eksplozji!");
		lista("piernik", "» Jest to przedmiot z: <w>eventu świątecznego (2024)</>", " ",
				"» Po zjedzeniu <y>piernika</> otrzymujesz efekt <g>szybkości kopania 10</>!");
		lista("arcus_magnus", "» Jest to przedmiot zdobyty podczas <w>Wydarzenia Halloweenowego 2026!</>", " ",
				"» Łuk, który pozwala na <y>niszczycielskie</> combo! Po trafieniu przeciwnika zadajesz mu <r>ogromne obrażenia</>, które zwiększają się z każdym trafieniem!");

		lista("rog_jednorozca", "Jest to przedmiot z:", "eventu walentynkowego (2026)", " ",
				"Po użyciu przywołujesz jednorożca, którym możesz jeździć! Niszczy bloki na swojej drodze! Ogłusza graczy, na których wpadniesz!");
		lista("cudowna_latarnia", "» Przedmiot z świątecznego wydarzenia 2025", " ",
				"» Po postawieniu otrzymujesz:", "» Regenerację V (20s)", "» Absorpcję VI (10s)", "» Siłę II (10s)", " ",
				"» Fontanna pozostanie aktywna przez 30 sekund!", "» Efekty działają w zasięgu 30 kratek", "» Zniszczenie fontanny usuwa efekty.");
		lista("wodny_trojzab", "» Jest to przedmiot zdobyty podczas wydarzenia wakacyjnego 2025!", " ",
				"» Po rzuceniu trójzębem w miejsce uderzenia uderza piorun, który zadaje obrażenia i odpycha pobliskich przeciwników!", " ",
				"» Klikając SHIFT możesz się wystrzelić w dowolnym miejscu!", " ", "Trwałość: 884");
		lista("chydro_klatka", "» Jest to przedmiot zdobyty podczas wydarzenia wakacyjnego 2025!", " ",
				"» Po użyciu wystrzeliwuje pocisk, który tworzy wodną klatkę więżącą czas przeciwników w miejscu!");
		lista("balonik_z_helem", "» Jest to przedmiot zdobyty podczas Dnia Dziecka 2025!", " ",
				"» Po aktywacji unosi się, niszcząc wszystkie bloki znajdujące się nad nim!");
		lista("blok_widmo", "» Jest to przedmiot zdobyty podczas Dnia Dziecka 2025!", " ",
				"» Po postawieniu na ziemi uwalnia energię, która obniża maksymalny limit serc pobliskim graczom na określony czas.");
		lista("zupka_wampira", "» Jest to przedmiot zdobyty podczas Wydarzenia Halloweenowego 2026!", " ",
				"» Po kliknięciu leczy cię do pełnego HP!");
		lista("wampirze_jablko", "» Jest to przedmiot zdobyty podczas Wydarzenia Halloweenowego 2026!", " ",
				"» Po zjedzeniu otrzymujesz na krótki czas Siłę II!");
		lista("totem_ulaskawienia", "» Jest to przedmiot zdobyty podczas Wydarzenia Halloweenowego 2026!", " ",
				"» Trzymając go po śmierci nie stracisz swoich przedmiotów!");
		lista("splesniala_kanapka", "» Jest to przedmiot zdobyty podczas Wydarzenia Szkolnego 2026!", " ",
				"» Po uderzeniu przeciwnika zarazisz go chorobą!");
		lista("zatruty_olowek", "» Jest to przedmiot zdobyty podczas Wydarzenia Szkolnego 2026!", " ",
				"» Po uderzeniu przeciwnika otrzymuje on negatywne efekty!");
		lista("wata_cukrowa", "Jest to przedmiot zdobyty podczas Wydarzenia Szkolnego 2026!", " ",
				"Po użyciu przywraca naprawę jednego z elementów twojej zbroi do pełnej trwałości.");
		nowy("rozga", "Wydarzenia Mikołajkowego 2026", "<r>Odrzuca</> z potężną siłą niegrzecznych graczy!");
		nowy("cieple_mleko", "Wydarzenia Mikołajkowego 2026", "Po wypiciu usuwa wszystkie <r>negatywne efekty</>! Również posiada mechanikę stakowania");
		lista("roza_kupidyna", "» Przedmiot zdobyty w <w>walentynki w 2026 roku</>!",
				"» Trzymaj go w ręce aby otrzymywać:",
				"<w>- Efekt odporności 1</>", "<w>- Efekt regeneracji 2</>", "<w>+5 dodatkowych serc</>");
		nowy("lopata_grincha", "Wydarzenia Mikołajkowego 2026", "Po <g>uderzeniu</> przeciwnika zaczyna się on <r>kręcić</> co sekundę przez 4 sekundy!");
		put("rozga", "Trafiony byt dostaje Odrzut V (mocno odlatuje), a ty Powolne opadanie na 5 s.",
				"Uderz przeciwnika.", "Bez cooldownu.");
		put("smoczy_miecz", "Miecz z Ostrością V i Aspektem ognia II. Wystrzeliwuje perłę Endermana.",
				"Prawy klik wystrzeliwuje perłę. Uderzaj normalnie.", "Niezniszczalny. Cooldown 1 min.");
		put("rog_jednorozca", "Przywołuje jednorożca (konia), na którym od razu siadasz na 10 s. Wjechanie w blok rozwala obszar 4 x 4 x 4.",
				"Prawy klik.", "Cooldown 60 s.");
		put("kosa", "Zamyka ciebie i byt przed tobą w klatce 6 x 6 x 7 ze szkła na 15 s. Ty dostajesz Pośpiech V i Siłę I, zamknięty Ślepotę i Nudności.",
				"Prawy klik.", "Cooldown 60 s. W klatce niszczyć można tylko bloki postawione w środku.");
		put("kostka_rubika", "Miesza losowo przedmioty w ekwipunku trafionego gracza (nie w twoim).",
				"Prawy klik na gracza.", "Cooldown 3 s.");
		put("roza_kupidyna", "Daje Regenerację II, Odporność I i dodatkowe serca.",
				"Trzymaj w drugiej ręce.", "Bez cooldownu.");
		put("cieple_mleko", "Zdejmuje wszystkie negatywne efekty.",
				"Prawy klik.", "Cooldown 5 s.");
		put("lizak", "Zmniejsza cię do około 1 bloka wysokości i daje Siłę I.",
				"Trzymaj w drugiej ręce.", "");
		put("piekielny_miecz", "Miecz z Ostrością V. Podpala trafionego na 8 s (także byty odporne na ogień).",
				"Uderz przeciwnika.", "Niezniszczalny.");
		put("wata_cukrowa", "Naprawia do pełna całą noszoną zbroję i narzędzia w rękach.",
				"Prawy klik.", "Zużywalna, bez cooldownu.");
		put("kroliczy_miecz", "Miecz z Ostrością V i podpaleniem na 4 s. Trafiony nie może skakać przez 6 s.",
				"Uderz przeciwnika.", "Niezniszczalny. Cooldown efektu 60 s.");
		put("turbo_trap", "Wykopuje dół 3 x 1 x 10 (szerokość, głębokość, wysokość) z ostrym naciekiem na dnie.",
				"Prawy klik w blok.", "Cooldown 60 s.");
		put("lopata_grincha", "Trafiony (gracz, bot lub byt) zamarza na 4 s i kręci się wokół własnej osi - pełny obrót 360° co sekundę.",
				"Uderz przeciwnika.", "Niezniszczalna. Cooldown 30 s.");
		put("wedka_gwardiana", "Zamiast haczyka wystrzeliwuje Gwardiana na 6 bloków. Trafiony dostaje Powolne Wydobywanie III na 5 s, a Gwardian znika po 5 s.",
				"Prawy klik.", "Bez cooldownu.");
		put("zatruty_olowek", "Trafiony dostaje Zatrucie, Osłabienie II i Nudności na 20 s.",
				"Uderz przeciwnika.", "Niezniszczalny. Cooldown 120 s.");
		put("arcus_magnus", "Łuk z nieskończonymi strzałami. Trafienia pod rząd zadają 1, 2, 4, 8, 16, 32, 64 obrażeń (potem stale 64). Pudło resetuje serię.",
				"Prawy klik.", "Na ekranie widać bieżące obrażenia i w nawiasie następne.");
		put("marchewkowy_miecz", "Trafiony zamarza na 3 s.",
				"Uderz przeciwnika.", "Niezniszczalny. Cooldown 30 s.");
		put("marchewkowa_kusza", "Trafiony strzałą byt zostaje przyciągnięty do ciebie.",
				"Strzelaj jak z kuszy.", "Niezniszczalna.");
		put("balonik_z_helem", "Niszczy bloki nad tobą (3 x 3, do 10 bloków w górę) i unosi cię.",
				"Prawy klik.", "Cooldown 40 s.");
		put("piernik", "Daje Pośpiech X na 10 s.",
				"Prawy klik.", "Cooldown 2 min.");
		put("zatruty_trunek", "Rzucany jak mikstura. W miejscu upadku powstaje obszar 7 x 8 na 15 s: byty co sekundę tracą 2 HP i dostają Nudności na 20 s.",
				"Prawy klik.", "Cooldown 70 s.");
		put("rozgotowana_kukurydza", "Rzucana jak mikstura. W miejscu upadku powstaje obszar 7 x 8 na 15 s: byty co sekundę tracą 2 HP i dostają Nudności na 20 s.",
				"Prawy klik.", "Cooldown 70 s.");
		put("splesniala_kanapka", "Trafiony dostaje Nudności, Osłabienie i Spowolnienie na 30 s oraz obrażenia co 2 s.",
				"Prawy klik na byta.", "Cooldown 10 s między użyciami, a po 3 użyciach 120 s.");
		put("anarchiczny_kilof", "Kilof z Wydajnością 13 i Fortuną 4 (nakładane automatycznie).",
				"Kop jak zwykłym kilofem.", "Niezniszczalny.");
		put("luk_kupidyna", "Strzały mają 25% szans, by oślepić trafionego na 10 s.",
				"Strzelaj jak z łuku.", "Niezniszczalny.");
		put("anarchia_korona", "Siła III, Odporność IV, Szczęście II, Odporność na ogień i Szybkość IV.",
				"Załóż na głowę.", "Niezniszczalna.");
		put("kulka_balwana", "Trafiony byt dostaje Spowolnienie I i Osłabienie I na 3 s.",
				"Rzuć jak śnieżkę.", "Bez cooldownu. Zużywalny: przy użyciu ubywa 1 sztuka.");
		put("dynamit", "Niszczy dokładnie jeden blok bedrocka.",
				"Prawy klik w bedrock.", "Zużywalny, bez cooldownu.");
		put("boski_topor", "Odrzuca byty w promieniu 15 bloków i daje ci 10 s niewrażliwości na obrażenia.",
				"Prawy klik.", "Cooldown 120 s.");

		// ===== Pety =====

		// ===== Serce Życia i Zmianki =====
		put("serce_zycia", "Dodaje 1 serce na stałe (bazowo masz 10, maksimum to 30).",
				"Prawy klik.", "Po śmierci tracisz 1 dodane serce, ale nigdy nie spadasz poniżej 10. Wypada z graczy (10%).");
		put("zmianki", "Losuje dodatkowe procenty obrażeń miecza od -10% do 60%. Im wyższy wynik, tym rzadszy.",
				"Prawy klik, a potem wybierz miecz z listy.", "Procenty widać w opisie miecza. Wypadają z graczy (5%).");

		// ===== Kostiumy =====
		kostium("mikolaj", "Mikołaj", "+4 serca, +10% obrażeń, odporność na zamarzanie.", "Działa cały czas po założeniu.");
		kostium("walentynki", "Walentynkowy", "+5 serc, +12% obrażeń, +5% obrony, 100% odporności na upadek.", "Działa cały czas po założeniu.");
		kostium("mim", "Mim", "+4 serca, +11% obrażeń. 3x Shift: Lustro bólu, przez 10 s obrażenia, które dostajesz, trafiają we wroga.", "3x Shift (cooldown 2 min).");
		kostium("pirat", "Pirat", "+13% obrażeń, ale 5% mniej obrony. Po zabiciu gracza leczysz 5 serc i kradniesz 3% jego majątku, po zabiciu innego bytu leczysz 2 serca.", "Działa cały czas po założeniu.");
		kostium("przeciwzakazeniowy", "Przeciwzakażeniowy", "Odporność na negatywne efekty, +3 serca, +10% obrony, +20% obrażeń dla przeciwnika (zarażenie).", "Działa cały czas po założeniu.");
		kostium("krolik", "Zabójczy Królik", "100% odporności na upadek, Szybkie Kopanie II, po pęknięciu totemu Siła II na 30 s oraz podwójny skok.", "Podwójny skok: skocz, puść spację w powietrzu i skocz drugi raz (co 15 s).");
		kostium("urwis", "Mały Urwis", "Szybkość II, 50% odporności na upadek, +10% obrażeń. Po zabiciu gracza kradniesz 3% jego majątku.", "Działa cały czas po założeniu.");
		kostium("nurek", "Nurek Głębinowy", "+4 serca, Szybkość II, +30% obrażeń w wodzie. Po wejściu do wody dostajesz Grację Delfina na 10 s.", "Gracja Delfina nie częściej niż co 30 s.");
		kostium("wampir", "Wampir", "Pocałunek wampira leczy za 7% zadanych obrażeń, +4 serca, +10% obrażeń. Po zabiciu gracza kradniesz 2% jego majątku.", "Działa cały czas po założeniu.");
		kostium("kgrinch", "Grinch", "+3 serca, +10% obrażeń. Po zabiciu gracza kradniesz 3% jego majątku. 3x Shift: Wybuch Grincha, przez 10 s nie da się na ciebie nałożyć eventówek (Kostka Rubika, klatka Kosy, negatywne efekty).", "3x Shift (cooldown 60 s).");

		// ===== Zbroje =====
		for (String s : new String[] { "helm", "klata", "spodnie", "buty" }) {
			put("zbroja_dolara_" + s, "Netherytowa zbroja z automatycznymi zaklęciami: Ochrona 10 i Niezniszczalność 10.",
					"Załóż na odpowiednią część ciała.", "Zaklęcia nakładają się same, gdy masz element w ekwipunku.");
			put("anarchiczna_zbroja_2_" + s, "Netherytowa zbroja z automatycznymi zaklęciami: Ochrona 7 i Niezniszczalność 7.",
					"Załóż na odpowiednią część ciała.", "Zaklęcia nakładają się same, gdy masz element w ekwipunku.");
		}

		// ===== Księgi =====
		put("ksiega_spowolnienia", "Może zostać nałożony na miecz.",
				"Masz 25% szans, że gracz, którego uderzysz, otrzyma efekt spowolnienia I (4 s).",
				"Weź księgę w jedną rękę, a miecz w drugą i kliknij prawym przyciskiem.");
		put("ksiega_pospiechu", "Może zostać nałożony na kilof.",
				"Otrzymujesz stały efekt pośpiechu II, gdy trzymasz przedmiot w ręce.",
				"Weź księgę w jedną rękę, a kilof w drugą i kliknij prawym przyciskiem.");
		put("ksiega_zatrucia", "Może zostać nałożony na miecz.",
				"Masz 25% szans, że gracz, którego uderzysz, otrzyma efekt trucizny I (4 s).",
				"Weź księgę w jedną rękę, a miecz w drugą i kliknij prawym przyciskiem.");
		put("ksiega_uniku", "Może zostać nałożony na spodnie.",
				"Masz 5% szans, że gdy ktoś cię uderzy, cios odbije się w niego, a ty nie tracisz zdrowia.",
				"Weź księgę w jedną rękę, a spodnie w drugą i kliknij prawym przyciskiem.");
		put("ender_rozszerzenie", "Dodaje 9 miejsc do twojego Ender Chesta.",
				"Prawy klik w powietrze. Maksymalnie 3 rozszerzenia (54 miejsca).",
				"Po rozszerzeniu otwierasz Ender Chest zwykłym prawym klikiem.");
		for (String s : new String[] { "helm", "klata", "spodnie", "buty" }) {
			put("ana_set_2_" + s, "Netherytowa zbroja z automatycznymi zaklęciami: Ochrona 6 i Niezniszczalność 6.",
					"Załóż jak zwykłą zbroję.", "Dostępna ze skrzyni Anarchicznej.");
		}
		ksiega("regeneracji", "Regeneracja", "Daje 2 razy szybszą regenerację serc.", "klatę (zbroję na tors)");
		ksiega("krytyczne", "Obrażenia Krytyczne", "25% szans, że trafienie krytyczne zadaje podwójne obrażenia.", "miecz");
		ksiega("ulaskawienia", "Ułaskawienie", "Przedmiot z zaklęciem nie wypada po śmierci i wraca po odrodzeniu.", "dowolny przedmiot");
		ksiega("wampiryzmu", "Wampiryzm", "Leczy 20% zadanych obrażeń.", "miecz");
		ksiega("wytrzymalosci", "Wytrzymałość", "Daje 40% większą wytrzymałość.", "zbroję albo narzędzie");
		ksiega("szczescia", "Szczęście", "Podwójny drop z bytu zabitego mieczem lub narzędziem z zaklęciem.", "miecz albo narzędzie");
		ksiega("szybkosci", "Szybkość", "Daje Szybkość II.", "buty");
		ksiega("wolnosci", "Wolność", "10% mniej obrażeń za każdą część zbroi z zaklęciem (maksimum 40%).", "część zbroi");
		ksiega("spadania", "Spadanie", "70% mniej obrażeń od upadku.", "spodnie");
		ksiega("niepodpalenia", "Niepodpalenie", "Daje Odporność na ogień i gasi płomienie na tobie.", "hełm");
		ksiega("mima", "Moc Mima", "Poniżej 4 serc jesteś nieśmiertelny przez 5 s.", "część zbroi");
		ksiega("zamrozenia", "Zamrożenie", "5% szans, że atakujący zamarznie na 4 s, gdy trzymasz miecz.", "miecz");
		ksiega("kzm", "Kradzież Życia Maksymalnego", "Po zabiciu bytu leczysz 1 serce.", "miecz");
		ksiega("piorunow", "Pioruny", "3% szans, że w atakującego uderzy piorun (90% jego HP, ogień w promieniu 5 bloków i zmutowany creeper), gdy trzymasz miecz.", "miecz");
		ksiega("ciernie", "Ciernie", "15% otrzymanych obrażeń wraca do atakującego.", "część zbroi");
		ksiega("serc", "Serca", "Daje +4 serca łącznie, jeśli którakolwiek część zbroi ma zaklęcie.", "część zbroi");
		ksiega("odbicia", "Odbicie", "5% szans na zablokowanie całego ciosu.", "część zbroi");
		ksiega("niewidzialnosci", "Niewidzialność", "Poniżej 4 serc: niewidzialność 5 s, Szybkość V, Regeneracja III, moby tracą cel.", "część zbroi");
		ksiega("oddychania", "Oddychanie", "Pozwala oddychać pod wodą.", "hełm");
		ksiega("autowytapiania", "Auto-Wytapianie", "Wydobyte rudy od razu się przetapiają.", "narzędzie (kilof, siekierę, łopatę)");
		ksiega("magnesu", "Magnes", "Wydobyte przedmioty trafiają prosto do ekwipunku.", "narzędzie (kilof, siekierę, łopatę)");
		ksiega("doswiadczenia", "Doświadczenie", "+2 XP za każdy wykopany blok i +5 XP za zabitego bytu.", "narzędzie (kilof, siekierę, łopatę)");
	}
}
