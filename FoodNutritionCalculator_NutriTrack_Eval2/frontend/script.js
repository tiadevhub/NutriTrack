const API = "/api";
const $ = id => document.getElementById(id);
const MEALS = ["Breakfast", "Lunch", "Dinner", "Snacks"];
const MEAL_COLOURS = ["var(--m1)", "var(--m2)", "var(--m3)", "var(--m4)"];
const CAT_COLOURS = {"Fruits": "var(--c-fruits)", "Vegetables": "var(--c-veg)", "Grains": "var(--c-grains)",
  "Protein Foods": "var(--c-protein)", "Dairy": "var(--c-dairy)"};
const SERVING_STEP = 0.25;
const PAGE_SIZE = 12;
let foods = [];
let allFoods = [];
let favouritesOnly = false;
let page = 1;
let toastTimer = null;
let labTimer = null;
let currentView = "dashboard";

/* ---------- helpers ---------- */
function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}
function toast(message, isError) {
  const box = $("toast");
  box.textContent = message;
  box.classList.toggle("error", !!isError);
  box.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => box.classList.remove("show"), isError ? 3800 : 2400);
}
function showError(e) { toast(e.message, true); }
async function request(path, options = {}) {
  const response = await fetch(API + path, options);
  const data = await response.json();
  if (!response.ok) throw new Error(data.error || "Request failed.");
  return data;
}
function post(path, values) {
  return request(path, {method: "POST", headers: {"Content-Type": "application/x-www-form-urlencoded"},
    body: new URLSearchParams(values)});
}
function number(value) { return String(Math.round(Number(value || 0) * 10 + 1e-9) / 10); }
function servingText(value) { return String(Math.round(Number(value || 0) * 100 + 1e-9) / 100); }
function percentOf(value, total) { return total > 0 ? value / total * 100 : 0; }
function plural(n, word) { return `${n} ${word}${n === 1 ? "" : "s"}`; }
function track(percent, colour, thin) {
  const t = el("div", "track" + (thin ? " thin" : ""));
  const f = el("div", "fill" + (percent > 100 ? " over" : ""));
  f.style.width = Math.min(100, percent) + "%";
  if (colour && percent <= 100) f.style.background = colour;
  t.append(f);
  return t;
}
function defaultMeal() {
  const h = new Date().getHours();
  return h < 11 ? "Breakfast" : h < 16 ? "Lunch" : h < 19 ? "Snacks" : "Dinner";
}

/* ---------- navigation ---------- */
function showView(name) {
  if (!$("view-" + name)) name = "dashboard";
  currentView = name;
  document.querySelectorAll(".view").forEach(v => v.classList.toggle("active", v.id === "view-" + name));
  document.querySelectorAll(".tab").forEach(t => t.classList.toggle("active", t.dataset.view === name));
  if (location.hash !== "#" + name) history.replaceState(null, "", "#" + name);
  window.scrollTo(0, 0);
  clearInterval(labTimer);
  if (name === "lab") { loadSystem().catch(showError); labTimer = setInterval(() => loadSystem().catch(() => {}), 3000); }
  if (name === "insights") loadInsights().catch(showError);
  if (name === "dashboard") { loadActivity().catch(() => {}); }
  if (name === "data") loadBackups().catch(showError);
}
document.querySelectorAll(".tab").forEach(tab => tab.addEventListener("click", () => showView(tab.dataset.view)));

/* ---------- foods ---------- */
async function loadFoods() {
  const q = encodeURIComponent($("searchInput").value);
  const category = encodeURIComponent($("categorySelect").value);
  const sort = encodeURIComponent($("sortSelect").value);
  const data = await request(`/foods/page?q=${q}&category=${category}&sort=${sort}&favourites=${favouritesOnly}&page=${page}&size=${PAGE_SIZE}`);
  foods = data.items;
  page = data.page;
  $("foodCount").textContent = plural(data.totalItems, "food");
  renderFoods();
  renderPager(data);
  allFoods = await request("/foods?sort=name");
  fillCompare();
  renderCustomList();
  await loadSearches();
}
function resetPageAndLoad() { page = 1; loadFoods().catch(showError); }
function renderPager(data) {
  const box = $("pager");
  box.innerHTML = "";
  if (data.totalPages <= 1) return;
  const prev = el("button", "button button-ghost", "Previous");
  prev.disabled = data.page <= 1;
  prev.onclick = () => { page = data.page - 1; loadFoods().catch(showError); };
  const next = el("button", "button button-ghost", "Next");
  next.disabled = data.page >= data.totalPages;
  next.onclick = () => { page = data.page + 1; loadFoods().catch(showError); };
  box.append(prev, el("span", "muted", `Page ${data.page} of ${data.totalPages}`), next);
}
async function loadSearches() {
  const words = await request("/searches");
  const box = $("recentSearches");
  box.innerHTML = "";
  if (!words.length) return;
  box.append(el("small", "muted", "Recent:"));
  words.forEach(word => {
    const chip = el("button", "chip", word);
    chip.type = "button";
    chip.onclick = () => { $("searchInput").value = word; resetPageAndLoad(); };
    box.append(chip);
  });
}
async function deleteCustomFood(food) {
  if (!confirm(`Delete custom food "${food.name}"?\nIt will also be removed from any meals and favourites that contain it.`)) return;
  try {
    const data = await post("/custom/delete", {id: food.id});
    toast(data.message);
    await refreshEverything();
  } catch (e) { showError(e); }
}
async function toggleFavourite(food) {
  try {
    await post(food.favourite ? "/favourites/remove" : "/favourites/add", {id: food.id});
    toast(food.favourite ? `${food.name} removed from favourites.` : `${food.name} added to favourites.`);
    await loadFoods();
    await loadFavourites();
    loadActivity().catch(() => {});
  } catch (e) { showError(e); }
}
function buildFoodCard(food) {
  const card = el("article", "food-card");
  card.style.setProperty("--cat", CAT_COLOURS[food.category] || "var(--line)");
  const top = el("div", "food-card-top");
  const titles = el("div", "food-titles");
  titles.append(el("strong", "", food.name), el("small", "", (food.custom ? food.category + " · Custom" : food.category) + " · " + food.serving));
  const star = el("button", "fav-btn" + (food.favourite ? " on" : ""), food.favourite ? "★" : "☆");
  star.type = "button";
  star.title = food.favourite ? "Remove from favourites" : "Add to favourites";
  star.setAttribute("aria-label", star.title + ": " + food.name);
  star.setAttribute("aria-pressed", String(food.favourite));
  star.onclick = () => toggleFavourite(food);
  top.append(titles, star);

  const meta = el("div", "food-meta", `${number(food.calories)} kcal · ${number(food.protein)} g protein`);
  const macros = el("small", "", `Carbs ${number(food.carbs)} g · Fat ${number(food.fat)} g · Fibre ${number(food.fibre)} g`);

  const row = el("div", "add-row");
  const meal = el("select");
  meal.setAttribute("aria-label", "Meal for " + food.name);
  MEALS.forEach(m => { const o = el("option", "", m); o.value = m; meal.append(o); });
  meal.value = defaultMeal();
  const qty = el("input");
  qty.type = "number"; qty.min = "0.1"; qty.max = "20"; qty.step = "0.25"; qty.value = "1";
  qty.setAttribute("aria-label", "Servings of " + food.name);
  const btn = el("button", "button", "Add");
  btn.type = "button";
  btn.onclick = async () => {
    try {
      await post("/add", {id: food.id, meal: meal.value, servings: qty.value});
      toast(`${food.name} added to ${meal.value}.`);
      await loadMeals();
    } catch (e) { showError(e); }
  };
  row.append(meal, qty, btn);
  card.append(top, meta, macros, row);
  if (food.custom) {
    const links = el("div", "card-links");
    const edit = el("button", "", "Edit"); edit.type = "button"; edit.onclick = () => openEdit(food);
    const del = el("button", "danger", "Delete"); del.type = "button"; del.onclick = () => deleteCustomFood(food);
    links.append(edit, del);
    card.append(links);
  }
  return card;
}
function renderFoods() {
  const list = $("foodList");
  list.innerHTML = "";
  if (!foods.length) {
    list.append(el("div", "empty-note", favouritesOnly && !$("searchInput").value && $("categorySelect").value === "All"
      ? "No favourites yet. Tap the ☆ on a food to add it." : "No foods match your search. Try a shorter word or choose All."));
  }
  foods.forEach(food => list.append(buildFoodCard(food)));
}
function setFavouritesOnly(value) {
  favouritesOnly = value;
  $("showAll").classList.toggle("active", !value);
  $("showFav").classList.toggle("active", value);
  resetPageAndLoad();
}
async function loadFavourites() {
  const favs = await request("/favourites");
  $("favCount").textContent = plural(favs.length, "food");
  $("favTabCount").textContent = favs.length;
  const list = $("favouriteList");
  list.innerHTML = "";
  if (!favs.length) list.append(el("div", "empty-note", "No favourites yet. Open Plan and tap the ☆ on a food."));
  favs.forEach(food => list.append(buildFoodCard(food)));
}

/* ---------- today ---------- */
async function loadMeals() {
  const data = await request("/meals");
  renderDashboard(data);
  renderMeals(data);
  await Promise.all([loadReport(), loadAnalytics(), loadSuggestions(), loadActivity()]);
}
function renderDashboard(data) {
  const remaining = data.goal - data.calories;
  const percent = percentOf(data.calories, data.goal);
  const over = remaining < 0;
  $("todayDate").textContent = new Date(data.date + "T12:00:00").toLocaleDateString(undefined, {weekday: "long", day: "numeric", month: "long"});
  $("calories").textContent = number(data.calories);
  $("goalValue").textContent = number(data.goal);
  $("goalPercent").textContent = Math.round(percent) + "%";
  $("goalStatus").textContent = data.status;
  $("goalStatus").classList.toggle("over", data.status === "Goal exceeded");
  $("remainingLabel").textContent = over ? "kcal over goal" : "kcal left";
  $("remainingValue").textContent = number(Math.abs(remaining));
  const remainingText = over ? `${number(Math.abs(remaining))} kcal over goal` : `${number(remaining)} kcal remaining`;
  $("remaining").textContent = remainingText;
  $("miniCalories").textContent = number(data.calories);
  $("miniGoal").textContent = number(data.goal);
  $("miniBar").style.width = Math.min(100, percent) + "%";
  $("miniBar").classList.toggle("over", percent > 100);
  $("fibre").textContent = number(data.fibre) + " g";
  renderPlate(data);
  renderNutrientBars(data);
}
/* The plate: one arc per meal, drawn as a share of the calorie goal */
function renderPlate(data) {
  const R = 100, C = 2 * Math.PI * R;
  const g = $("plateArcs");
  if (!g.children.length) {
    MEALS.forEach((name, i) => {
      const c = document.createElementNS("http://www.w3.org/2000/svg", "circle");
      c.setAttribute("class", "plate-arc");
      c.setAttribute("cx", "170"); c.setAttribute("cy", "170"); c.setAttribute("r", String(R));
      c.style.stroke = MEAL_COLOURS[i];
      g.append(c);
    });
  }
  let used = 0;
  const over = data.calories > data.goal;
  MEALS.forEach((name, i) => {
    const arc = g.children[i];
    const mealCal = data.meals[name].calories;
    let len = data.goal > 0 ? mealCal / data.goal * C : 0;
    len = Math.max(0, Math.min(len, C - used));
    const gap = len > 4 ? 2 : 0;
    arc.setAttribute("stroke-dasharray", `${Math.max(0, len - gap)} ${C}`);
    arc.setAttribute("stroke-dashoffset", String(-used));
    arc.classList.toggle("over", over);
    used += len;
  });
  const box = $("mealBars");
  box.innerHTML = "";
  MEALS.forEach((name, i) => {
    const meal = data.meals[name];
    const share = data.mealPercent[name] || 0;
    const li = el("li");
    const dot = el("i", "dot"); dot.style.background = MEAL_COLOURS[i];
    const label = el("span", "", name);
    const val = el("b", "", `${number(meal.calories)} kcal`);
    val.append(el("small", "", data.calories > 0 ? Math.round(share) + "%" : ""));
    li.append(dot, label, val);
    box.append(li);
  });
}
function renderNutrientBars(data) {
  const rows = [{key: "protein", label: "Protein"}, {key: "carbs", label: "Carbohydrates"},
    {key: "fat", label: "Fat"}, {key: "fibre", label: "Fibre"}];
  const box = $("nutrientBars");
  box.innerHTML = "";
  rows.forEach(r => {
    const intake = data[r.key], target = data.targets[r.key];
    const percent = percentOf(intake, target);
    const item = el("div", "nutrient");
    const head = el("div", "nutrient-head");
    head.append(el("span", "", r.label), el("b", "", `${number(intake)} / ${number(target)} g`));
    const t = track(percent, null, true);
    t.setAttribute("role", "progressbar");
    t.setAttribute("aria-label", r.label + " progress");
    t.setAttribute("aria-valuemin", "0"); t.setAttribute("aria-valuemax", "100");
    t.setAttribute("aria-valuenow", String(Math.min(100, Math.round(percent))));
    item.append(head, t, el("small", "muted", percent > 100 ? `${Math.round(percent)}% of target, above target` : `${Math.round(percent)}% of target`));
    box.append(item);
  });
}
async function loadAnalytics() {
  const a = await request("/analytics");
  const bars = $("catBars");
  bars.innerHTML = "";
  const total = Object.values(a.categories).reduce((s, v) => s + v, 0);
  Object.keys(a.categories).forEach(cat => {
    const cal = a.categories[cat];
    const row = el("div");
    const head = el("div", "bar-head");
    head.append(el("span", "", cat), el("b", "", total > 0 ? `${number(cal)} kcal` : "0"));
    row.append(head, track(percentOf(cal, total), CAT_COLOURS[cat], true));
    bars.append(row);
  });
  const top = $("topList");
  top.innerHTML = "";
  if (!a.top.length) top.append(el("li", "muted", "Add a food in Plan to see what drives your day."));
  a.top.forEach(c => {
    const li = el("li");
    li.append(el("span", "", c.name), el("b", "", `${number(c.calories)} kcal`), track(c.percent, "var(--accent)", true));
    top.append(li);
  });
  $("distinctNote").textContent = a.distinctFoods > 0
    ? `${plural(a.distinctFoods, "different food")} today` + (a.runnersUp.length ? `. Next in line: ${a.runnersUp.join(", ")}.` : ".") : "";
}
async function loadSuggestions() {
  const s = await request("/suggestions");
  const list = $("fitList");
  list.innerHTML = "";
  $("fitNote").textContent = s.remaining > 0 ? `${number(s.remaining)} kcal left. Highest protein first.` : "You are at or over your goal today.";
  s.foods.forEach(f => {
    const li = el("li");
    const info = el("div");
    info.append(el("strong", "", f.name), el("small", "", `${number(f.calories)} kcal · ${number(f.protein)} g protein`));
    const btn = el("button", "button button-ghost", "Add");
    btn.type = "button";
    btn.onclick = async () => {
      const meal = defaultMeal();
      try { await post("/add", {id: f.id, meal, servings: 1}); toast(`${f.name} added to ${meal}.`); await loadMeals(); } catch (e) { showError(e); }
    };
    li.append(info, btn);
    list.append(li);
  });
}
async function loadActivity() {
  const items = await request("/activity?limit=8");
  const list = $("activityList");
  list.innerHTML = "";
  if (!items.length) list.append(el("li", "muted", "Nothing yet. Actions you take appear here."));
  items.forEach(e => {
    const li = el("li");
    li.append(el("time", "", e.time.substring(5)), el("span", "", e.message), el("span", "who", e.thread));
    list.append(li);
  });
  $("activityMeta").textContent = "Written by a background thread";
}

/* ---------- meals ---------- */
async function changeServings(mealName, foodId, newServings) {
  try {
    await post("/servings", {meal: mealName, id: foodId, servings: newServings});
    await loadMeals();
  } catch (e) {
    showError(e);
    await loadMeals();
  }
}
function renderMeals(data) {
  const container = $("mealSections");
  container.innerHTML = "";
  MEALS.forEach((name, idx) => {
    const meal = data.meals[name];
    const block = el("div", "meal-block");
    const title = el("div", "meal-title");
    const dot = el("i"); dot.style.background = MEAL_COLOURS[idx];
    title.append(dot, el("span", "", name), el("small", "", number(meal.calories) + " kcal"));
    block.append(title);

    meal.items.forEach(entry => {
      const line = el("div", "meal-entry");
      const info = el("div", "entry-info");
      info.append(el("strong", "", entry.food.name),
        el("small", "", `${number(entry.calories)} kcal · P ${number(entry.protein)} · C ${number(entry.carbs)} · F ${number(entry.fat)} · Fibre ${number(entry.fibre)} g`));
      const stepper = el("div", "stepper");
      const minus = el("button", "", "−"); minus.type = "button";
      minus.title = "Decrease servings"; minus.setAttribute("aria-label", "Decrease servings of " + entry.food.name);
      const input = el("input"); input.type = "number"; input.step = "0.25"; input.min = "0.1"; input.max = "20";
      input.value = servingText(entry.servings);
      input.setAttribute("aria-label", "Servings of " + entry.food.name);
      const plus = el("button", "", "+"); plus.type = "button";
      plus.title = "Increase servings"; plus.setAttribute("aria-label", "Increase servings of " + entry.food.name);
      minus.onclick = () => changeServings(name, entry.food.id, Number((entry.servings - SERVING_STEP).toFixed(2)));
      plus.onclick = () => changeServings(name, entry.food.id, Number((entry.servings + SERVING_STEP).toFixed(2)));
      input.onchange = () => changeServings(name, entry.food.id, input.value.trim());
      input.onkeydown = ev => { if (ev.key === "Enter") input.blur(); };
      stepper.append(minus, input, plus);
      const remove = el("button", "remove-btn", "Remove"); remove.type = "button";
      remove.onclick = async () => {
        try { await post("/remove", {meal: name, id: entry.food.id}); await loadMeals(); } catch (e) { showError(e); }
      };
      line.append(info, stepper, remove);
      block.append(line);
    });
    if (!meal.items.length) block.append(el("div", "meal-entry muted", "Nothing here yet. Add a food from the library."));
    if (meal.items.length) {
      const clear = el("button", "clear-btn", "Clear " + name.toLowerCase()); clear.type = "button";
      clear.onclick = async () => {
        try { await post("/clear", {meal: name}); toast(name + " cleared."); await loadMeals(); } catch (e) { showError(e); }
      };
      block.append(clear);
    }
    container.append(block);
  });
}

/* ---------- report ---------- */
async function loadReport() { renderReport(await request("/report")); }
function renderReport(r) {
  const sheet = $("reportSheet");
  sheet.innerHTML = "";
  const head = el("header", "report-head");
  const titles = el("div");
  const brand = el("p", "report-brand"); brand.append(el("span", "brand-icon small", "✦"), document.createTextNode("NutriTrack"));
  titles.append(brand, el("h1", "", "Daily nutrition report"));
  const when = el("div", "report-date");
  when.append(el("strong", "", r.date), el("small", "muted", "Generated from today's meal plan"));
  head.append(titles, when);
  sheet.append(head);

  const goalBox = el("div", "report-goal" + (r.status === "Goal exceeded" ? " over" : ""));
  goalBox.append(el("span", "pill", r.status), el("strong", "", `${number(r.calories)} of ${number(r.goal)} kcal`), el("span", "muted", r.statusDetail));
  sheet.append(goalBox);

  sheet.append(el("h3", "", "Daily totals"));
  const totals = el("div", "report-totals");
  [["Calories", number(r.calories) + " kcal"], ["Protein", number(r.protein) + " g"], ["Carbohydrates", number(r.carbs) + " g"],
   ["Fats", number(r.fat) + " g"], ["Fibre", number(r.fibre) + " g"]].forEach(pair => {
    const box = el("div", "report-total");
    box.append(el("small", "", pair[0]), el("strong", "", pair[1]));
    totals.append(box);
  });
  sheet.append(totals);

  sheet.append(el("h3", "", "Highlights"));
  const hl = el("div", "report-highlights");
  const most = el("div", "highlight");
  most.append(el("small", "", "Most consumed food"),
    el("strong", "", r.mostConsumed ? r.mostConsumed.name : "None yet"),
    el("span", "muted", r.mostConsumed ? `${servingText(r.mostConsumed.servings)} serving(s) across all meals` : "Add foods to see this"));
  const best = el("div", "highlight");
  best.append(el("small", "", "Highest-protein meal"),
    el("strong", "", r.highestProteinMeal ? r.highestProteinMeal.name : "None yet"),
    el("span", "muted", r.highestProteinMeal ? `${number(r.highestProteinMeal.protein)} g protein` : "Add foods to see this"));
  hl.append(most, best);
  sheet.append(hl);

  sheet.append(el("h3", "", "Meal-by-meal summary"));
  const table = el("table", "report-table");
  const headRow = el("tr");
  ["Meal", "Items", "Calories", "Protein", "Carbs", "Fat", "Fibre"].forEach(t => headRow.append(el("th", "", t)));
  table.append(headRow);
  MEALS.forEach(name => {
    const m = r.meals[name];
    const row = el("tr");
    [name, String(m.items.length), number(m.calories) + " kcal", number(m.protein) + " g", number(m.carbs) + " g",
     number(m.fat) + " g", number(m.fibre) + " g"].forEach((t, i) => row.append(el(i === 0 ? "th" : "td", "", t)));
    table.append(row);
  });
  const totalRow = el("tr", "total-row");
  const itemCount = MEALS.reduce((sum, n) => sum + r.meals[n].items.length, 0);
  ["Total", String(itemCount), number(r.calories) + " kcal", number(r.protein) + " g", number(r.carbs) + " g",
   number(r.fat) + " g", number(r.fibre) + " g"].forEach((t, i) => totalRow.append(el(i === 0 ? "th" : "td", "", t)));
  table.append(totalRow);
  const tableWrap = el("div", "table-wrap"); tableWrap.append(table);
  sheet.append(tableWrap);

  const detail = el("div", "report-meals");
  MEALS.forEach(name => {
    const m = r.meals[name];
    const box = el("div", "report-meal");
    box.append(el("h4", "", `${name} · ${number(m.calories)} kcal`));
    if (!m.items.length) box.append(el("p", "muted", "Nothing logged."));
    const ul = el("ul");
    m.items.forEach(item => ul.append(el("li", "", `${item.food.name} × ${servingText(item.servings)} (${number(item.calories)} kcal, ${number(item.protein)} g protein)`)));
    box.append(ul);
    detail.append(box);
  });
  sheet.append(detail);
  sheet.append(el("p", "tiny-note", "Nutrition values are approximate educational estimates, not medical advice."));
}
function printReport() {
  showView("report");
  document.body.classList.add("print-report");
  window.print();
}
window.addEventListener("afterprint", () => document.body.classList.remove("print-report"));

/* ---------- insights ---------- */
function todayText() {
  const d = new Date();
  return d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
}
async function loadInsights() {
  const [w, days] = await Promise.all([request("/weekly"), request("/history")]);
  renderWeekly(w);
  renderHistory(days);
}
function renderWeekly(w) {
  const chart = $("weeklyChart");
  const facts = $("weeklyFacts");
  chart.innerHTML = ""; facts.innerHTML = "";
  if (!w.days.length) {
    chart.append(el("div", "empty-note", "No saved days yet. Add some foods and press Save today now."));
    return;
  }
  const W = 700, H = 250, pad = 36, base = H - 34;
  const max = Math.max(...w.days.map(d => Math.max(d.calories, d.goal))) * 1.1 || 1;
  const bw = Math.min(56, (W - pad * 2) / w.days.length * 0.6);
  const step = (W - pad * 2) / w.days.length;
  const ns = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", `0 0 ${W} ${H}`);
  svg.setAttribute("role", "img");
  svg.setAttribute("aria-label", "Calories per saved day against the goal");
  const add = (tag, attrs, text) => {
    const n = document.createElementNS(ns, tag);
    Object.keys(attrs).forEach(k => n.setAttribute(k, attrs[k]));
    if (text !== undefined) n.textContent = text;
    svg.append(n);
    return n;
  };
  add("line", {x1: pad, x2: W - pad, y1: base, y2: base, class: "axis"});
  w.days.forEach((d, i) => {
    const x = pad + step * i + (step - bw) / 2;
    const h = d.calories / max * (base - 24);
    const y = base - h;
    add("rect", {x, y, width: bw, height: Math.max(h, 1), rx: 4, fill: d.withinGoal ? "var(--leaf)" : "var(--chilli)"});
    add("text", {x: x + bw / 2, y: y - 6, "text-anchor": "middle"}, Math.round(d.calories));
    const gy = base - d.goal / max * (base - 24);
    add("line", {x1: x - 6, x2: x + bw + 6, y1: gy, y2: gy, class: "goal-tick"});
    add("text", {x: x + bw / 2, y: base + 18, "text-anchor": "middle"}, d.date.substring(5));
  });
  chart.append(svg);
  chart.append(el("p", "muted small", "Green days stayed within the goal, red days went over. The dark tick marks that day's goal."));

  const fact = (label, value, note) => {
    const wrap = el("div");
    const dd = el("dd", "", value);
    if (note) dd.append(el("small", "", note));
    wrap.append(el("dt", "", label), dd);
    facts.append(wrap);
  };
  fact("Average calories", number(w.averageCalories) + " kcal");
  fact("Average protein", number(w.averageProtein) + " g");
  fact("Days within goal", `${w.daysWithinGoal} of ${w.days.length}`);
  if (w.highestProteinDay) fact("Highest protein", number(w.highestProteinDay.protein) + " g", w.highestProteinDay.date);
  if (w.highestCalorieDay) fact("Highest calories", number(w.highestCalorieDay.calories) + " kcal", w.highestCalorieDay.date);
}
function renderHistory(days) {
  const box = $("historyList");
  box.innerHTML = "";
  if (!days.length) { box.append(el("div", "empty-note", "No saved days yet.")); return; }
  days.slice().reverse().forEach(d => {
    const row = el("div", "history-entry");
    row.append(el("b", "", d.date));
    const mid = el("div");
    mid.append(el("span", "", `${number(d.calories)} kcal · ${number(d.protein)} g protein · ${number(d.carbs)} g carbs · ${number(d.fat)} g fat`));
    mid.append(el("small", "", d.summary));
    const right = el("div");
    right.append(el("span", "tag" + (d.withinGoal ? "" : " over"), d.withinGoal ? "Within goal" : "Over goal"));
    const del = el("button", "remove-btn", "Delete"); del.type = "button"; del.style.marginLeft = ".8rem";
    del.onclick = async () => {
      if (!confirm(`Delete the saved day ${d.date}?`)) return;
      try { await post("/history/delete", {date: d.date}); toast("Saved day deleted."); await loadInsights(); } catch (e) { showError(e); }
    };
    right.append(del);
    row.append(mid, right);
    box.append(row);
  });
}

/* ---------- tools ---------- */
async function loadRecommendations() {
  const items = await request("/recommendations");
  $("recommendations").innerHTML = "";
  items.forEach(f => {
    const row = el("div", "recommend-item");
    row.append(el("span", "", f.name), el("b", "", number(f.protein) + " g protein"));
    $("recommendations").append(row);
  });
}
function fillCompare() {
  ["compareA", "compareB"].forEach(id => {
    const select = $(id);
    const old = select.value;
    select.innerHTML = "";
    allFoods.forEach(f => { const o = el("option", "", f.name); o.value = f.id; select.append(o); });
    if (old) select.value = old;
  });
  if ($("compareA").value === $("compareB").value && allFoods.length > 1) $("compareB").selectedIndex = 1;
}
async function compareFoods() {
  try {
    if ($("compareA").value === $("compareB").value) throw new Error("Choose two different foods to compare.");
    const data = await request(`/compare?a=${$("compareA").value}&b=${$("compareB").value}`);
    const metrics = ["calories", "protein", "carbs", "fat", "fibre"];
    const labels = {calories: "Calories (kcal)", protein: "Protein (g)", carbs: "Carbohydrates (g)", fat: "Fat (g)", fibre: "Fibre (g)"};
    const table = el("table", "compare-table");
    const header = el("tr");
    ["Nutrient", data.first.name, data.second.name].forEach(value => header.append(el("th", "", value)));
    table.append(header);
    metrics.forEach(k => {
      const row = el("tr");
      [labels[k], number(data.first[k]), number(data.second[k])].forEach(value => row.append(el("td", "", value)));
      table.append(row);
    });
    $("compareResult").replaceChildren(table);
  } catch (e) { showError(e); }
}
function renderCustomList() {
  const box = $("customList");
  box.innerHTML = "";
  const mine = allFoods.filter(f => f.custom);
  if (!mine.length) { box.append(el("div", "empty-note", "You have not added any foods yet. Use the form above, or import a CSV file in Data.")); return; }
  mine.forEach(f => {
    const row = el("div", "custom-row");
    const info = el("div");
    info.append(el("strong", "", f.name), el("small", "", `${f.category} · ${f.serving} · ${number(f.calories)} kcal · ${number(f.protein)} g protein`));
    const links = el("div", "card-links");
    const edit = el("button", "", "Edit"); edit.type = "button"; edit.onclick = () => openEdit(f);
    const del = el("button", "danger", "Delete"); del.type = "button"; del.onclick = () => deleteCustomFood(f);
    links.append(edit, del);
    row.append(info, links);
    box.append(row);
  });
}
function openEdit(food) {
  const form = $("editForm");
  ["id", "name", "serving", "category", "calories", "protein", "carbs", "fat", "fibre"].forEach(k => { form.elements[k].value = food[k]; });
  $("editDialog").showModal();
}
$("editCancel").addEventListener("click", () => $("editDialog").close());
$("editForm").addEventListener("submit", async e => {
  if (e.submitter && e.submitter.value !== "save") return;
  e.preventDefault();
  const values = Object.fromEntries(new FormData(e.target).entries());
  try {
    const data = await post("/custom/update", values);
    $("editDialog").close();
    toast(data.message);
    await refreshEverything();
  } catch (err) { showError(err); }
});

/* ---------- data ---------- */
const EXAMPLE_CSV = "name,category,serving,calories,protein,carbs,fat,fibre\n" +
  "Moong Dal Chilla,Protein Foods,1 piece,95,6.5,12,2.4,2.1\n" +
  "Idli,Grains,2 pieces,116,3.9,24,0.4,1.2\n" +
  "\"Dal, Tadka\",Protein Foods,1 bowl,180,9.5,24,5.5,6\n" +
  "Banana Shake,Dairy,1 glass,210,7,38,4,2.5\n";
$("csvExample").addEventListener("click", () => { $("csvText").value = EXAMPLE_CSV; });
$("csvFile").addEventListener("change", e => {
  const file = e.target.files[0];
  if (!file) return;
  if (file.size > 200000) { toast("That file is larger than 200 KB.", true); return; }
  const reader = new FileReader();
  reader.onload = () => { $("csvText").value = String(reader.result); toast(`Loaded ${file.name}. Review it, then press Import foods.`); };
  reader.readAsText(file);
  e.target.value = "";
});
$("importBtn").addEventListener("click", async () => {
  try {
    const r = await post("/import", {csv: $("csvText").value});
    const box = $("importResult");
    box.innerHTML = "";
    box.append(el("p", "", `${plural(r.imported, "food")} imported, ${r.skipped} skipped.`));
    if (r.errors.length) {
      const ul = el("ul");
      r.errors.forEach(t => ul.append(el("li", "", t)));
      box.append(ul);
    }
    if (r.imported > 0) { toast("Import finished."); await refreshEverything(); }
  } catch (e) { showError(e); }
});

/* ---------- backup and restore ---------- */
async function loadBackups() {
  const files = await request("/backups");
  const box = $("backupList");
  box.innerHTML = "";
  if (!files.length) { box.append(el("div", "empty-note", "No backups yet. Press Back up now to create one.")); return; }
  files.forEach(name => {
    const row = el("div", "custom-row");
    const info = el("div");
    info.append(el("strong", "", name), el("small", "", name.startsWith("foods-") ? "Custom foods" : "Saved days"));
    const btn = el("button", "button button-ghost", "Restore");
    btn.type = "button";
    btn.onclick = () => restoreBackup(name);
    row.append(info, btn);
    box.append(row);
  });
}
async function restoreBackup(name) {
  if (!confirm(`Restore from ${name}?`)) return;
  try {
    const r = await post("/restore", {name});
    const box = $("restoreResult");
    box.innerHTML = "";
    box.append(el("p", "", `${r.imported} restored, ${r.skipped} skipped.`));
    if (r.errors.length) {
      const ul = el("ul");
      r.errors.forEach(t => ul.append(el("li", "", t)));
      box.append(ul);
    }
    toast("Restore finished.");
    await refreshEverything();
  } catch (e) { showError(e); }
}
$("backupBtn").addEventListener("click", async () => {
  try {
    const r = await post("/backup", {});
    toast(r.message);
    await loadBackups();
  } catch (e) { showError(e); }
});

/* ---------- lab ---------- */
function stateChip(state) { return el("span", "state-chip st-" + state, state); }
async function loadSystem() {
  const s = await request("/system");
  const table = $("threadTable");
  table.innerHTML = "";
  const head = el("tr");
  ["Thread", "State", "Daemon", "Priority"].forEach(t => head.append(el("th", "", t)));
  table.append(head);
  s.threads.forEach(t => {
    const row = el("tr");
    const st = el("td"); st.append(stateChip(t.state));
    row.append(el("td", "", t.name), st, el("td", "", t.daemon ? "yes" : "no"), el("td", "", String(t.priority)));
    table.append(row);
  });
  $("labServed").textContent = `${plural(s.requestsServed, "request")} served · answered by ${s.currentThread}`;

  const box = $("bufferBox");
  box.innerHTML = "";
  const filled = Math.round(s.logger.queued / s.logger.capacity * 20);
  const slots = el("div", "buffer-slots");
  for (let i = 0; i < 20; i++) slots.append(el("i", i < filled ? "on" : ""));
  box.append(el("div", "", `Buffer: ${s.logger.queued} of ${s.logger.capacity} slots used`), slots,
    el("small", "muted", `${s.logger.produced} events produced · ${s.logger.consumed} consumed · auto-saver every ${s.autoSaver.intervalSeconds} s (runs: ${s.autoSaver.runs}, last: ${s.autoSaver.lastRun})`));
  $("dbUrl").textContent = s.database.url;
  const facts = $("dbFacts");
  facts.innerHTML = "";
  [["Foods", s.database.foods], ["Favourites", s.database.favourites], ["Meal entries", s.database.mealEntries],
   ["Saved days", s.database.savedDays], ["Activity rows", s.database.activity]].forEach(p => {
    const wrap = el("div");
    wrap.append(el("dt", "", p[0]), el("dd", "", String(p[1])));
    facts.append(wrap);
  });
}
$("raceForm").addEventListener("submit", async e => {
  e.preventDefault();
  const btn = e.target.querySelector("button");
  btn.disabled = true; btn.textContent = "Running…";
  try {
    const r = await request(`/lab/race?threads=${$("raceThreads").value}&increments=${$("raceIncrements").value}`);
    const box = $("raceResult");
    box.innerHTML = "";
    box.append(el("p", "muted small", `${r.threads} threads × ${r.increments} increments. Expected total: ${r.expected}.`));
    [["Plain int", r.unsafe, "No protection: updates get lost."],
     ["volatile int", r.volatile, "Visible to every thread, but count++ is still three steps."],
     ["synchronized method", r.synchronized, "The lock makes each increment atomic."]].forEach(p => {
      const lost = r.expected - p[1].value;
      const row = el("div", "race-row");
      const head = el("div", "bar-head");
      const b = el("b", lost === 0 ? "good" : "bad", `${p[1].value} ${lost === 0 ? "· correct" : `· ${lost} lost`}`);
      head.append(el("span", "", `${p[0]} (${p[1].ms} ms)`), b);
      const t = track(percentOf(p[1].value, r.expected), lost === 0 ? "var(--leaf)" : "var(--chilli)", true);
      row.append(head, t, el("small", "muted", p[2]));
      box.append(row);
    });
    if (r.unsafe.value === r.expected) box.append(el("p", "muted small", "The plain counter got lucky this time. Lost updates need threads to overlap, so run it again or raise the increments."));
  } catch (err) { showError(err); }
  btn.disabled = false; btn.textContent = "Run race";
});
$("statesBtn").addEventListener("click", async e => {
  const btn = e.target;
  btn.disabled = true; btn.textContent = "Running…";
  try {
    const r = await request("/lab/states");
    const box = $("statesResult");
    box.innerHTML = "";
    r.phases.forEach(ph => {
      const sec = el("div");
      sec.append(el("h4", "", ph.title));
      const table = el("table", "plain");
      const head = el("tr");
      ["Thread", "State", "Daemon", "Priority"].forEach(t => head.append(el("th", "", t)));
      table.append(head);
      ph.rows.forEach(row => {
        const tr = el("tr");
        const st = el("td"); st.append(stateChip(row.state));
        tr.append(el("td", "", row.name), st, el("td", "", row.daemon ? "yes" : "no"), el("td", "", String(row.priority)));
        table.append(tr);
      });
      const wrap = el("div", "table-wrap"); wrap.append(table);
      sec.append(wrap);
      box.append(sec);
    });
    const tr = el("div");
    tr.append(el("h4", "", "Execution trace"));
    const ul = el("ol", "trace");
    r.trace.forEach(t => ul.append(el("li", "", t)));
    tr.append(ul);
    box.append(tr);
  } catch (err) { showError(err); }
  btn.disabled = false; btn.textContent = "Run states demo";
});

/* ---------- start ---------- */
async function refreshEverything() {
  await loadFoods();
  await loadFavourites();
  await loadMeals();
  await loadRecommendations();
}
async function init() {
  try {
    await loadFoods(); await loadFavourites(); await loadMeals(); await loadRecommendations();
    $("serverStatus").textContent = "● Server connected"; $("serverStatus").classList.add("ok");
    if (currentView === "insights") loadInsights().catch(showError);
  } catch (e) {
    $("serverStatus").textContent = "Server offline";
    toast("Start the Java server before using NutriTrack.", true);
  }
}
$("searchInput").addEventListener("input", () => { clearTimeout(window.searchTimer); window.searchTimer = setTimeout(resetPageAndLoad, 250); });
$("categorySelect").addEventListener("change", resetPageAndLoad);
$("sortSelect").addEventListener("change", resetPageAndLoad);
$("showAll").addEventListener("click", () => setFavouritesOnly(false));
$("showFav").addEventListener("click", () => setFavouritesOnly(true));
$("goalForm").addEventListener("submit", async e => {
  e.preventDefault();
  try { await post("/goal", {goal: $("goalInput").value}); toast("Calorie goal updated."); $("goalInput").value = ""; await loadMeals(); } catch (err) { showError(err); }
});
$("customForm").addEventListener("submit", async e => {
  e.preventDefault();
  const values = Object.fromEntries(new FormData(e.target).entries());
  try {
    await post("/custom", values);
    toast("Custom food added.");
    e.target.reset();
    e.target.elements.serving.value = "1 serving";
    await loadFoods();
    await loadRecommendations();
    loadActivity().catch(() => {});
  } catch (err) { showError(err); }
});
$("compareButton").addEventListener("click", compareFoods);
$("printReport").addEventListener("click", printReport);
$("refreshReport").addEventListener("click", () => loadReport().then(() => toast("Report refreshed.")).catch(showError));
async function saveToday() {
  try { await post("/history", {date: todayText()}); toast("Today saved."); if (currentView === "insights") await loadInsights(); } catch (e) { showError(e); }
}
$("saveHistory").addEventListener("click", saveToday);
$("saveToday").addEventListener("click", saveToday);
window.addEventListener("hashchange", () => showView(location.hash.replace("#", "") || "dashboard"));
showView(location.hash.replace("#", "") || "dashboard");
init();
