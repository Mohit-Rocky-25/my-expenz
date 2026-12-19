# My Expenz

A fast, private, local-first personal expense and budget tracker. Everything runs directly in the browser and persists in `localStorage` with zero backend required.

## Features

- **Income & Expense Tracking**: Add transactions with description, amount, date, and category.
- **Live Summary Cards**: Net balance, total income, total expenses, and current-month totals.
- **Monthly Budget Guardrails**: Set a monthly spend limit and track progress in real time.
- **Expense Breakdown**: Category-wise horizontal bar chart for the active month.
- **Search & Filters**: Filter by keyword, type, category, or month.
- **Multi-Currency Display**: Switch between `INR`, `USD`, `EUR`, and `GBP`.
- **CSV Export**: Download the currently filtered transactions as a `.csv` file.
- **Light & Dark Theme**: Follows system preference by default with a manual toggle.
- **Accessible & Responsive**: Keyboard-friendly dialogs, after-interaction validation, and a container-query table that stacks into cards on narrow screens.

## Quick Start

Open [index.html](index.html) directly in your browser, or run a lightweight local server:

```bash
npm start
```

Then visit `http://localhost:3000`.

## Project Structure

```text
my-expenz/
├── index.html      # App layout, semantic forms, dialogs, and responsive table
├── styles.css      # Theme tokens, light/dark modes, responsive grid & card table
├── app.js          # Local storage state, CRUD, filters, budget & CSV export
├── package.json    # Project metadata and helper scripts
├── .gitignore      # Ignore OS, editor, and temporary files
└── README.md       # Documentation
```

## Roadmap

- Edit existing transactions inline
- Recurring bills and subscriptions
- JSON backup and restore import
- Month-over-month spending trends
