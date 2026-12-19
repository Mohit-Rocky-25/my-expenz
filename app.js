(() => {
  const STORAGE_KEY = "my-expenz-data-v1";
  const THEME_KEY = "my-expenz-theme";

  const CATEGORIES = {
    expense: [
      "Food & Dining",
      "Groceries",
      "Transport",
      "Bills & Utilities",
      "Housing & Rent",
      "Shopping",
      "Health",
      "Entertainment",
      "Education",
      "Other",
    ],
    income: [
      "Salary",
      "Freelance",
      "Allowance",
      "Investments",
      "Refund",
      "Gift",
      "Other",
    ],
  };

  const CURRENCY_LOCALES = {
    INR: "en-IN",
    USD: "en-US",
    EUR: "de-DE",
    GBP: "en-GB",
  };

  const todayISO = () => {
    const now = new Date();
    const y = now.getFullYear();
    const m = String(now.getMonth() + 1).padStart(2, "0");
    const d = String(now.getDate()).padStart(2, "0");
    return `${y}-${m}-${d}`;
  };

  const currentMonthISO = () => todayISO().slice(0, 7);

  const defaultState = () => ({
    currency: "INR",
    monthlyBudget: 0,
    transactions: [],
  });

  const loadState = () => {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      const parsed = JSON.parse(raw);
      return {
        currency: CURRENCY_LOCALES[parsed.currency] ? parsed.currency : "INR",
        monthlyBudget: Number(parsed.monthlyBudget) > 0 ? Number(parsed.monthlyBudget) : 0,
        transactions: Array.isArray(parsed.transactions) ? parsed.transactions : [],
      };
    } catch {
      return defaultState();
    }
  };

  const state = loadState();

  const saveState = () => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // Ignore storage quota/access errors
    }
  };

  const formatMoney = (value) => {
    const locale = CURRENCY_LOCALES[state.currency] || "en-IN";
    return new Intl.NumberFormat(locale, {
      style: "currency",
      currency: state.currency,
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(value);
  };

  const formatDate = (iso) => {
    if (!iso) return "";
    const [y, m, d] = iso.split("-").map(Number);
    const dt = new Date(y, m - 1, d);
    return new Intl.DateTimeFormat(undefined, {
      year: "numeric",
      month: "short",
      day: "numeric",
    }).format(dt);
  };

  // DOM references
  const themeMeta = document.querySelector('meta[name="color-scheme"]');
  const themeToggle = document.getElementById("theme-toggle");
  const currencySelect = document.getElementById("currency-select");

  const statBalance = document.getElementById("stat-balance");
  const statCount = document.getElementById("stat-count");
  const statIncome = document.getElementById("stat-income");
  const statIncomeMonth = document.getElementById("stat-income-month");
  const statExpense = document.getElementById("stat-expense");
  const statExpenseMonth = document.getElementById("stat-expense-month");
  const statBudgetRemaining = document.getElementById("stat-budget-remaining");
  const statBudgetDetail = document.getElementById("stat-budget-detail");
  const budgetProgress = document.getElementById("budget-progress");
  const budgetStatusBadge = document.getElementById("budget-status-badge");

  const txForm = document.getElementById("tx-form");
  const txTitle = document.getElementById("tx-title");
  const txAmount = document.getElementById("tx-amount");
  const txDate = document.getElementById("tx-date");
  const txCategory = document.getElementById("tx-category");
  const txSubmitBtn = document.getElementById("tx-submit-btn");

  const categoryBars = document.getElementById("category-bars");
  const breakdownScope = document.getElementById("breakdown-scope");

  const filterQ = document.getElementById("filter-q");
  const filterType = document.getElementById("filter-type");
  const filterCategory = document.getElementById("filter-category");
  const filterMonth = document.getElementById("filter-month");
  const resetFiltersBtn = document.getElementById("reset-filters-btn");

  const tbody = document.getElementById("transactions-tbody");
  const tableWrapper = document.querySelector(".table-wrapper");
  const emptyState = document.getElementById("empty-state");
  const exportCsvBtn = document.getElementById("export-csv-btn");

  const openBudgetBtn = document.getElementById("open-budget-btn");
  const budgetDialog = document.getElementById("budget-dialog");
  const budgetForm = document.getElementById("budget-form");
  const budgetInput = document.getElementById("budget-input");
  const cancelBudgetBtn = document.getElementById("cancel-budget-btn");

  const openClearBtn = document.getElementById("open-clear-btn");
  const clearDialog = document.getElementById("clear-dialog");
  const toastEl = document.getElementById("status-toast");

  let toastTimer;
  const showToast = (message) => {
    clearTimeout(toastTimer);
    toastEl.textContent = message;
    toastEl.hidden = false;
    toastTimer = setTimeout(() => {
      toastEl.hidden = true;
    }, 2800);
  };

  // --- Theme toggle (System default vs opposite literal override) ---
  const systemPrefersDark = () => window.matchMedia("(prefers-color-scheme: dark)").matches;

  const getCurrentRenderedScheme = () => {
    const content = themeMeta.content;
    if (content === "dark" || content === "light") return content;
    return systemPrefersDark() ? "dark" : "light";
  };

  themeToggle.addEventListener("click", () => {
    const target = getCurrentRenderedScheme() === "dark" ? "light" : "dark";
    const systemScheme = systemPrefersDark() ? "dark" : "light";

    if (target === systemScheme) {
      try {
        localStorage.removeItem(THEME_KEY);
      } catch {
        // Ignore storage errors
      }
      themeMeta.content = "light dark";
    } else {
      try {
        localStorage.setItem(THEME_KEY, target);
      } catch {
        // Ignore storage errors
      }
      themeMeta.content = target;
    }
  });

  window.addEventListener("storage", (e) => {
    if (e.key === THEME_KEY) {
      themeMeta.content = e.newValue === "light" || e.newValue === "dark" ? e.newValue : "light dark";
    }
  });

  // --- Accessible :user-invalid ARIA sync & fallback ---
  const linkError = (el, shown) => {
    const errorId = el.dataset.error;
    if (!errorId) return;
    const ids = (el.getAttribute("aria-describedby") || "")
      .split(/\s+/)
      .filter((id) => id && id !== errorId);
    if (shown) ids.push(errorId);
    if (ids.length) el.setAttribute("aria-describedby", ids.join(" "));
    else el.removeAttribute("aria-describedby");
  };

  const announcer = document.createElement("div");
  announcer.setAttribute("aria-live", "polite");
  announcer.classList.add("visually-hidden");
  document.body.append(announcer);

  let announceTimer;
  let announcedField;

  const spokenText = (node) => {
    const copy = node.cloneNode(true);
    copy.querySelectorAll('[aria-hidden="true"]').forEach((n) => n.remove());
    copy.querySelectorAll('[role="img"][aria-label]').forEach((n) => {
      n.replaceWith(`${n.getAttribute("aria-label")}: `);
    });
    return copy.textContent.replace(/\s+/g, " ").trim();
  };

  const announceError = (el) => {
    const error = document.getElementById(el.dataset.error);
    if (!error) return;
    const label = el.labels?.[0] ? `${spokenText(el.labels[0])}: ` : "";
    clearTimeout(announceTimer);
    announcer.textContent = "";
    announcedField = el;
    announceTimer = setTimeout(() => {
      announcer.textContent = label + spokenText(error);
    }, 450);
  };

  const supportsUserInvalid = CSS.supports("selector(:user-invalid)");
  const dirtyState = new WeakMap();
  const flagged = new WeakSet();
  const announced = new WeakSet();

  const isFieldInvalid = (el) => {
    if (supportsUserInvalid) return el.matches(":user-invalid");
    return el.classList.contains("user-invalid-fallback");
  };

  const syncAria = (el, announce = false) => {
    if (!el.matches?.("input, select, textarea")) return;
    const invalid = isFieldInvalid(el);
    if (invalid) {
      if (announce && !announced.has(el)) {
        announceError(el);
        announced.add(el);
      }
      el.setAttribute("aria-invalid", "true");
      linkError(el, true);
      flagged.add(el);
    } else if (flagged.has(el) || el.getAttribute("aria-invalid") !== "true") {
      el.setAttribute("aria-invalid", "false");
      linkError(el, false);
      flagged.delete(el);
      announced.delete(el);
      if (announcedField === el) {
        clearTimeout(announceTimer);
        announcer.textContent = "";
      }
    }
  };

  document.querySelectorAll("input, select, textarea").forEach((el) => syncAria(el));

  document.addEventListener(
    "blur",
    (e) => {
      if (!supportsUserInvalid && e.target.checkValidity) {
        const s = dirtyState.get(e.target) || { hasInteracted: false, hasBlurred: false };
        s.hasBlurred = true;
        dirtyState.set(e.target, s);
        if (s.hasInteracted) {
          e.target.classList.toggle("user-invalid-fallback", !e.target.validity.valid);
        }
      }
      syncAria(e.target, true);
    },
    true
  );

  document.addEventListener("input", (e) => {
    if (!supportsUserInvalid && e.target.checkValidity) {
      const s = dirtyState.get(e.target) || { hasInteracted: false, hasBlurred: false };
      s.hasInteracted = true;
      dirtyState.set(e.target, s);
      if (s.hasBlurred) {
        e.target.classList.toggle("user-invalid-fallback", !e.target.validity.valid);
      }
    }
    if (e.target.hasAttribute("aria-invalid")) syncAria(e.target);
  });

  document.addEventListener(
    "change",
    (e) => {
      if (!supportsUserInvalid && e.target.checkValidity) {
        const s = dirtyState.get(e.target) || { hasInteracted: false, hasBlurred: false };
        s.hasInteracted = true;
        dirtyState.set(e.target, s);
        if (s.hasBlurred) {
          e.target.classList.toggle("user-invalid-fallback", !e.target.validity.valid);
        }
      }
      syncAria(e.target, true);
    },
    true
  );

  document.addEventListener(
    "invalid",
    (e) => {
      if (!supportsUserInvalid) {
        dirtyState.set(e.target, { hasInteracted: true, hasBlurred: true });
        e.target.classList.add("user-invalid-fallback");
      }
      announced.add(e.target);
      syncAria(e.target);
    },
    true
  );

  document.addEventListener(
    "reset",
    (e) => {
      setTimeout(() => {
        [...e.target.elements].forEach((el) => {
          dirtyState.delete(el);
          el.classList.remove("user-invalid-fallback");
          syncAria(el);
        });
      });
    },
    true
  );

  // --- Dialog light-dismiss fallback for browsers without closedBy ---
  if (!("closedBy" in HTMLDialogElement.prototype)) {
    [budgetDialog, clearDialog].forEach((dialog) => {
      dialog.addEventListener("click", (event) => {
        if (event.target !== dialog) return;
        const rect = dialog.getBoundingClientRect();
        const inside =
          rect.top <= event.clientY &&
          event.clientY <= rect.top + rect.height &&
          rect.left <= event.clientX &&
          event.clientX <= rect.left + rect.width;
        if (!inside) dialog.close();
      });
    });
  }

  // --- Populate categories ---
  const getSelectedType = () => txForm.querySelector('input[name="type"]:checked')?.value || "expense";

  const populateCategorySelect = (type) => {
    txCategory.textContent = "";
    const placeholder = document.createElement("option");
    placeholder.value = "";
    placeholder.textContent = "Choose category...";
    txCategory.append(placeholder);

    CATEGORIES[type].forEach((cat) => {
      const opt = document.createElement("option");
      opt.value = cat;
      opt.textContent = cat;
      txCategory.append(opt);
    });

    txSubmitBtn.textContent = type === "income" ? "Save Income" : "Save Expense";
  };

  const populateFilterCategories = () => {
    const prev = filterCategory.value || "all";
    const unique = [...new Set([...CATEGORIES.expense, ...CATEGORIES.income])].sort();
    filterCategory.textContent = "";

    const allOpt = document.createElement("option");
    allOpt.value = "all";
    allOpt.textContent = "All categories";
    filterCategory.append(allOpt);

    unique.forEach((cat) => {
      const opt = document.createElement("option");
      opt.value = cat;
      opt.textContent = cat;
      filterCategory.append(opt);
    });

    filterCategory.value = unique.includes(prev) ? prev : "all";
  };

  txForm.querySelectorAll('input[name="type"]').forEach((radio) => {
    radio.addEventListener("change", () => {
      populateCategorySelect(getSelectedType());
    });
  });

  // --- Custom amount check (> 0) ---
  const validatePositiveAmount = (inputEl, allowZero = false) => {
    const raw = inputEl.value.trim();
    if (!raw || inputEl.validity.patternMismatch) {
      inputEl.setCustomValidity("");
      return;
    }
    const num = Number(raw);
    if (Number.isNaN(num) || (allowZero ? num < 0 : num <= 0)) {
      inputEl.setCustomValidity(allowZero ? "Enter 0 or a positive amount." : "Amount must be greater than zero.");
    } else {
      inputEl.setCustomValidity("");
    }
  };

  txAmount.addEventListener("input", () => validatePositiveAmount(txAmount, false));
  budgetInput.addEventListener("input", () => validatePositiveAmount(budgetInput, true));

  // --- Rendering ---
  const getFilteredTransactions = () => {
    const q = filterQ.value.trim().toLowerCase();
    const type = filterType.value;
    const cat = filterCategory.value;
    const month = filterMonth.value;

    return state.transactions
      .filter((tx) => {
        if (type !== "all" && tx.type !== type) return false;
        if (cat !== "all" && tx.category !== cat) return false;
        if (month && !tx.date.startsWith(month)) return false;
        if (q) {
          const hay = `${tx.title} ${tx.category}`.toLowerCase();
          if (!hay.includes(q)) return false;
        }
        return true;
      })
      .sort((a, b) => {
        if (b.date !== a.date) return b.date.localeCompare(a.date);
        return (b.createdAt || 0) - (a.createdAt || 0);
      });
  };

  const renderSummary = () => {
    const thisMonth = currentMonthISO();
    let totalIncome = 0;
    let totalExpense = 0;
    let monthIncome = 0;
    let monthExpense = 0;

    for (const tx of state.transactions) {
      const amt = Number(tx.amount) || 0;
      const inMonth = tx.date?.startsWith(thisMonth);
      if (tx.type === "income") {
        totalIncome += amt;
        if (inMonth) monthIncome += amt;
      } else {
        totalExpense += amt;
        if (inMonth) monthExpense += amt;
      }
    }

    const balance = totalIncome - totalExpense;
    statBalance.textContent = formatMoney(balance);
    statCount.textContent =
      state.transactions.length === 1
        ? "1 entry recorded"
        : `${state.transactions.length} entries recorded`;

    statIncome.textContent = formatMoney(totalIncome);
    statIncomeMonth.textContent = `This month: ${formatMoney(monthIncome)}`;
    statExpense.textContent = formatMoney(totalExpense);
    statExpenseMonth.textContent = `This month: ${formatMoney(monthExpense)}`;

    budgetStatusBadge.className = "badge";
    if (state.monthlyBudget > 0) {
      const pct = Math.round((monthExpense / state.monthlyBudget) * 100);
      const remaining = state.monthlyBudget - monthExpense;
      budgetProgress.value = Math.min(pct, 100);

      if (remaining < 0) {
        statBudgetRemaining.textContent = `${formatMoney(Math.abs(remaining))} over`;
        budgetStatusBadge.textContent = `${pct}% used`;
        budgetStatusBadge.classList.add("badge-over");
      } else if (pct >= 80) {
        statBudgetRemaining.textContent = `${formatMoney(remaining)} left`;
        budgetStatusBadge.textContent = `${pct}% used`;
        budgetStatusBadge.classList.add("badge-warn");
      } else {
        statBudgetRemaining.textContent = `${formatMoney(remaining)} left`;
        budgetStatusBadge.textContent = `${pct}% used`;
        budgetStatusBadge.classList.add("badge-ok");
      }
      statBudgetDetail.textContent = `${formatMoney(monthExpense)} of ${formatMoney(state.monthlyBudget)} spent this month.`;
    } else {
      budgetProgress.value = 0;
      statBudgetRemaining.textContent = "No limit";
      budgetStatusBadge.textContent = "Not set";
      statBudgetDetail.textContent = 'Click "Set budget" to track monthly spend.';
    }
  };

  const renderBreakdown = () => {
    const scopeMonth = filterMonth.value || currentMonthISO();
    breakdownScope.textContent = scopeMonth === currentMonthISO() ? "Current month" : scopeMonth;

    const totals = new Map();
    let grandTotal = 0;

    for (const tx of state.transactions) {
      if (tx.type !== "expense") continue;
      if (!tx.date?.startsWith(scopeMonth)) continue;
      const amt = Number(tx.amount) || 0;
      totals.set(tx.category, (totals.get(tx.category) || 0) + amt);
      grandTotal += amt;
    }

    categoryBars.textContent = "";

    if (grandTotal === 0) {
      const empty = document.createElement("p");
      empty.className = "muted small";
      empty.textContent = "No expenses recorded for this month yet.";
      categoryBars.append(empty);
      return;
    }

    const sorted = [...totals.entries()].sort((a, b) => b[1] - a[1]);
    for (const [cat, amt] of sorted) {
      const pct = Math.round((amt / grandTotal) * 100);
      const row = document.createElement("div");
      row.className = "bar-row";

      const meta = document.createElement("div");
      meta.className = "bar-meta";

      const name = document.createElement("span");
      name.textContent = cat;

      const value = document.createElement("strong");
      value.textContent = `${formatMoney(amt)} (${pct}%)`;

      meta.append(name, value);

      const track = document.createElement("div");
      track.className = "bar-track";

      const fill = document.createElement("div");
      fill.className = "bar-fill";
      fill.style.inlineSize = `${Math.max(pct, 2)}%`;

      track.append(fill);
      row.append(meta, track);
      categoryBars.append(row);
    }
  };

  const renderTable = () => {
    const items = getFilteredTransactions();
    tbody.textContent = "";

    if (items.length === 0) {
      tableWrapper.hidden = true;
      emptyState.hidden = false;
      return;
    }

    tableWrapper.hidden = false;
    emptyState.hidden = true;

    for (const tx of items) {
      const tr = document.createElement("tr");

      const th = document.createElement("th");
      th.scope = "row";
      th.textContent = tx.title;

      const tdCat = document.createElement("td");
      tdCat.textContent = tx.category;

      const tdType = document.createElement("td");
      const pill = document.createElement("span");
      pill.className = tx.type === "income" ? "pill pill-income" : "pill pill-expense";
      pill.textContent = tx.type === "income" ? "Income" : "Expense";
      tdType.append(pill);

      const tdDate = document.createElement("td");
      tdDate.textContent = formatDate(tx.date);

      const tdAmt = document.createElement("td");
      tdAmt.className = `num-col ${tx.type === "income" ? "amt-income" : "amt-expense"}`;
      const sign = tx.type === "income" ? "+" : "−";
      tdAmt.textContent = `${sign}${formatMoney(Number(tx.amount) || 0)}`;

      const tdAct = document.createElement("td");
      tdAct.className = "action-col";
      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn-row-delete";
      delBtn.textContent = "Delete";
      delBtn.setAttribute("aria-label", `Delete ${tx.title}`);
      delBtn.addEventListener("click", () => {
        state.transactions = state.transactions.filter((item) => item.id !== tx.id);
        saveState();
        renderAll();
        showToast(`Deleted "${tx.title}"`);
      });
      tdAct.append(delBtn);

      tr.append(th, tdCat, tdType, tdDate, tdAmt, tdAct);
      tbody.append(tr);
    }
  };

  const renderAll = () => {
    renderSummary();
    renderBreakdown();
    renderTable();
  };

  // --- Events ---
  txForm.addEventListener("submit", (e) => {
    e.preventDefault();
    validatePositiveAmount(txAmount, false);

    if (!txForm.checkValidity()) {
      const firstInvalid = txForm.querySelector(":invalid");
      firstInvalid?.focus();
      return;
    }

    const type = getSelectedType();
    const entry = {
      id: typeof crypto.randomUUID === "function" ? crypto.randomUUID() : `${Date.now()}-${Math.random()}`,
      type,
      title: txTitle.value.trim(),
      amount: Math.round(Number(txAmount.value.trim()) * 100) / 100,
      date: txDate.value,
      category: txCategory.value,
      createdAt: Date.now(),
    };

    state.transactions.push(entry);
    saveState();

    const prevDate = txDate.value;
    txForm.reset();
    txDate.value = prevDate || todayISO();
    populateCategorySelect(getSelectedType());

    renderAll();
    showToast(`Saved ${entry.type}: ${entry.title}`);
    txTitle.focus();
  });

  currencySelect.addEventListener("change", () => {
    state.currency = currencySelect.value;
    saveState();
    renderAll();
    showToast(`Currency switched to ${state.currency}`);
  });

  [filterQ, filterType, filterCategory, filterMonth].forEach((el) => {
    el.addEventListener("input", renderAll);
    el.addEventListener("change", renderAll);
  });

  resetFiltersBtn.addEventListener("click", () => {
    filterQ.value = "";
    filterType.value = "all";
    filterCategory.value = "all";
    filterMonth.value = "";
    renderAll();
  });

  // Budget dialog
  openBudgetBtn.addEventListener("click", () => {
    budgetInput.value = state.monthlyBudget > 0 ? String(state.monthlyBudget) : "";
    budgetInput.setCustomValidity("");
    budgetDialog.showModal();
  });

  cancelBudgetBtn.addEventListener("click", () => {
    budgetDialog.close("cancel");
  });

  budgetForm.addEventListener("submit", (e) => {
    validatePositiveAmount(budgetInput, true);
    if (!budgetForm.checkValidity()) {
      e.preventDefault();
      budgetInput.focus();
      return;
    }
    const val = Number(budgetInput.value.trim());
    state.monthlyBudget = val > 0 ? Math.round(val * 100) / 100 : 0;
    saveState();
    renderSummary();
    showToast(state.monthlyBudget > 0 ? `Budget set to ${formatMoney(state.monthlyBudget)}` : "Monthly budget cleared");
  });

  // Clear all dialog
  openClearBtn.addEventListener("click", () => {
    if (state.transactions.length === 0) {
      showToast("No transactions to clear");
      return;
    }
    clearDialog.showModal();
  });

  clearDialog.addEventListener("close", () => {
    if (clearDialog.returnValue === "confirm") {
      state.transactions = [];
      saveState();
      renderAll();
      showToast("All transactions cleared");
    }
  });

  // CSV export
  const csvEscape = (value) => {
    const str = String(value ?? "");
    return /[",\n\r]/.test(str) ? `"${str.replaceAll('"', '""')}"` : str;
  };

  exportCsvBtn.addEventListener("click", () => {
    const rows = getFilteredTransactions();
    if (rows.length === 0) {
      showToast("Nothing to export");
      return;
    }
    const header = ["Date", "Type", "Description", "Category", "Amount", "Currency"];
    const lines = [
      header.join(","),
      ...rows.map((tx) =>
        [tx.date, tx.type, tx.title, tx.category, tx.amount, state.currency].map(csvEscape).join(",")
      ),
    ];
    const blob = new Blob([lines.join("\r\n")], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `my-expenz-${todayISO()}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    showToast(`Exported ${rows.length} row(s) to CSV`);
  });

  // Initial setup
  currencySelect.value = state.currency;
  txDate.value = todayISO();
  populateCategorySelect("expense");
  populateFilterCategories();
  renderAll();
})();
