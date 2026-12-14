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

	private Opisy() {
	}

	private static void put(String id, String co, String uzycie, String uwagi) {
		OPISY.put(id, new String[] { co, uzycie, uwagi });
	}

	/** Opis przedmiotu o danym id (np. "kosa") albo null, gdy nie ma. */
	public static ItemLore lore(String id) {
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
