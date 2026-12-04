import {
  accountBalances, accounts, balanceAt, cashFlow, categories, dateKey, dayLabel, daysInMonth,
  defaultLimits, expenseBreakdown, expenseCategories, incomeCategories, isDateKey, money,
  monthLabel, monthlyTransactions, parseCents, sampleLedger, shiftMonth, sortedTransactions, totals,
} from './ledger.js'
import { paintBalanceArt, paintFlow, paintIcons } from './visuals.js'

const storageKey = 'finaxce.ledger.v1'
const today = dateKey()
const currentMonth = today.slice(0, 7)
const pages = { overview: 'Overview', transactions: 'Transactions', budgets: 'Budgets', accounts: 'Accounts' }
const accountNames = Object.fromEntries(accounts.map(({ id, name }) => [id, name]))
const pageContent = document.querySelector('#page-content')
const pageTitle = document.querySelector('#page-title')
const monthFilter = document.querySelector('#month-filter')
const editor = document.querySelector('#editor')
const editorContent = document.querySelector('#editor-content')
const toast = document.querySelector('#toast')
const navLinks = [...document.querySelectorAll('[data-page]')]
const transactionFilters = { query: '', type: 'all', account: 'all' }
const seed = sampleLedger()

let data = loadLedger()
let page = pageFromHash()
let selectedMonth = currentMonth
let selectedRange = '1M'
let showBalance = true
let toastTimer
let chartObserver

function readLedger() {
  const stored = localStorage.getItem(storageKey)
  if (stored === null) return null
  const ledger = JSON.parse(stored)
  if (!Array.isArray(ledger?.transactions) || !ledger.budgets || typeof ledger.budgets !== 'object') {
    throw new Error('Invalid ledger data')
  }
  return ledger
}

function loadLedger() {
  try {
    return readLedger() ?? seed
  } catch {
    return seed
  }
}

function commit(update) {
  let next
  try {
    const latest = readLedger() ?? seed
    next = update(latest)
    localStorage.setItem(storageKey, JSON.stringify(next))
  } catch {
    return false
  }
  data = next
  render()
  return true
}

function escape(value) {
  return String(value).replace(/[&<>"']/g, char => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  })[char])
}

function icon(name) {
  return `<span data-icon="${name}" aria-hidden="true"></span>`
}

function pageFromHash() {
  const hash = location.hash.slice(1)
  return Object.hasOwn(pages, hash) ? hash : 'overview'
}

function monthOptions() {
  const months = Array.from({ length: 12 }, (_, index) => shiftMonth(currentMonth, -index))
  const transactionMonths = data.transactions.map(transaction => transaction.date.slice(0, 7))
  return [...new Set([...months, ...transactionMonths, ...Object.keys(data.budgets), selectedMonth])]
    .sort((first, second) => second.localeCompare(first))
    .map(month => `<option value="${month}">${monthLabel(month)}</option>`)
    .join('')
}

function setPage() {
  page = pageFromHash()
  render()
  window.scrollTo(0, 0)
  pageTitle.focus({ preventScroll: true })
}

function render() {
  chartObserver?.disconnect()
  chartObserver = undefined
  pageTitle.textContent = pages[page]
  document.title = `${pages[page]} · Finaxce`
  for (const link of navLinks) {
    if (link.dataset.page === page) link.setAttribute('aria-current', 'page')
    else link.removeAttribute('aria-current')
  }
  document.querySelector('#month-control').hidden = !['overview', 'budgets'].includes(page)
  monthFilter.innerHTML = monthOptions()
  monthFilter.value = selectedMonth

  const views = {
    overview: renderOverview,
    transactions: renderTransactions,
    budgets: renderBudgets,
    accounts: renderAccounts,
  }
  pageContent.innerHTML = views[page]()
  paintIcons()
  if (page === 'overview') setupCharts()
}

function renderOverview() {
  const monthTransactions = monthlyTransactions(data.transactions, selectedMonth)
  const { income, expense } = totals(monthTransactions)
  const priorMonth = shiftMonth(selectedMonth, -1)
  const balance = balanceAt(data.transactions, selectedMonth + '-' + daysInMonth(selectedMonth))
  const previous = balanceAt(data.transactions, priorMonth + '-' + daysInMonth(priorMonth))
  const change = previous === 0 ? null : ((balance - previous) / Math.abs(previous)) * 100
  const changeText = change === null ? '' : `${change >= 0 ? '+' : '−'}${Math.abs(change).toFixed(1)}%`
  const recent = sortedTransactions(monthTransactions).slice(0, 5)
  const series = cashFlow(data.transactions, selectedMonth, selectedRange)

  return `
    <div class="dashboard">
      <section class="panel balance-card" aria-labelledby="balance-heading">
        <canvas id="balance-art" aria-hidden="true"></canvas>
        <div class="balance-content">
          <div class="balance-label">
            <h2 id="balance-heading">Total balance</h2>
            <button class="icon-button balance-toggle" type="button" data-action="toggle-balance"
              aria-label="${showBalance ? 'Hide balance' : 'Show balance'}">
              ${icon(showBalance ? 'eye' : 'eyeOff')}
            </button>
          </div>
          <div class="balance-value">${showBalance ? money(balance) : '<span aria-label="Balance hidden">••••••</span>'}</div>
          ${showBalance && change !== null ? `
            <div class="balance-change">
              <span class="trend-badge ${change < 0 ? 'negative' : ''}">
                ${icon(change < 0 ? 'trendDown' : 'trend')}${changeText}
              </span>
              <span>vs. last month</span>
            </div>` : ''}
          <div class="balance-metrics">
            <div><span class="metric-icon income-icon">${icon('arrowDownLeft')}</span>
              <span><span class="metric-label">Income</span><strong>${showBalance ? money(income) : '••••'}</strong></span>
            </div>
            <div><span class="metric-icon expense-icon">${icon('arrowUpRight')}</span>
              <span><span class="metric-label">Expenses</span><strong>${showBalance ? money(expense) : '••••'}</strong></span>
            </div>
          </div>
        </div>
      </section>

      <section class="panel flow-card" aria-labelledby="flow-heading">
        <div class="panel-heading">
          <h2 id="flow-heading">Cash flow</h2>
          <div class="segmented" role="group" aria-label="Cash flow date range">
            ${['7D', '1M', '3M'].map(range => `<button type="button" data-range="${range}"
              aria-pressed="${selectedRange === range}">${range}</button>`).join('')}
          </div>
        </div>
        <div class="chart-legend">
          <span><i class="legend-dot income-dot"></i>Income</span>
          <span><i class="legend-dot expense-dot"></i>Expenses</span>
        </div>
        <div class="chart-body">
          <canvas id="flow-chart" aria-hidden="true"></canvas>
          <div id="chart-tooltip" class="chart-tooltip" aria-hidden="true" hidden></div>
          <span class="sr-only">${series.map(point => `${point.label}: income ${money(point.income)}, expenses ${money(point.expense)}.`).join(' ')}</span>
        </div>
      </section>

      <section class="panel activity-card" aria-labelledby="activity-heading">
        <div class="panel-heading">
          <h2 id="activity-heading">Recent transactions</h2>
          <a class="text-link" href="#transactions" data-reset-filters>View all</a>
        </div>
        ${recent.length ? `<ul class="transaction-list">${recent.map(transaction => transactionRow(transaction)).join('')}</ul>` :
    '<p class="empty-state">No transactions for this month.</p>'}
      </section>

      <section class="panel spending-card" aria-labelledby="spending-heading">
        <div class="panel-heading">
          <h2 id="spending-heading">Spending breakdown</h2>
          <a class="text-link" href="#budgets">Budgets</a>
        </div>
        ${spendingChart(monthTransactions, expense)}
      </section>
    </div>`
}

function spendingChart(transactions, total) {
  const breakdown = expenseBreakdown(transactions).filter(entry => entry.cents > 0)
  if (!breakdown.length) return '<p class="empty-state">No expenses for this month.</p>'

  let from = 0
  const stops = breakdown.map(entry => {
    const to = from + (entry.cents / total) * 100
    const stop = `${entry.color} ${from}% ${to}%`
    from = to
    return stop
  })

  return `
    <div class="spending-chart">
      <div class="donut" style="--donut:conic-gradient(${stops.join(',')})">
        <div class="donut-center"><span>Total spent</span><strong>${money(total)}</strong></div>
      </div>
      <ul class="spend-legend">
        ${breakdown.map(entry => `<li><i class="legend-dot" style="--dot:${entry.color}"></i>
          <span>${entry.label}</span><strong>${money(entry.cents)}</strong></li>`).join('')}
      </ul>
    </div>`
}

function transactionRow(transaction, listMode = false) {
  const category = categories[transaction.category]
  const inflow = transaction.type === 'income'
  return `
    <li>
      <button class="transaction-row" type="button" data-edit-transaction="${escape(transaction.id)}">
        <span class="category-icon" style="--category-color:${category.color}">${icon(category.icon)}</span>
        <span class="transaction-name">
          <strong>${escape(transaction.name)}</strong>
          <small>${category.label}${listMode ? ` · ${accountNames[transaction.account]}` : ''}</small>
        </span>
        <span class="transaction-detail">
          <strong class="${inflow ? 'income-text' : ''}">${inflow ? '+' : '−'}${money(transaction.cents)}</strong>
          <small>${dayLabel(transaction.date)}${listMode ? `, ${transaction.date.slice(0, 4)}` : ''}</small>
        </span>
      </button>
    </li>`
}

function renderTransactions() {
  return `
    <section class="panel ledger-panel" aria-label="Transactions">
      <div class="filter-bar">
        <label class="search-field">
          ${icon('search')}
          <input type="search" id="search-transactions" aria-label="Search transactions"
            placeholder="Search transactions" value="${escape(transactionFilters.query)}">
        </label>
        <div class="ledger-filters">
          <label class="select-wrap">
            <select id="filter-type" aria-label="Transaction type">
              ${Object.entries({ all: 'All types', expense: 'Expenses', income: 'Income' })
    .map(([id, name]) => `<option value="${id}" ${transactionFilters.type === id ? 'selected' : ''}>${name}</option>`).join('')}
            </select>${icon('chevronDown')}
          </label>
          <label class="select-wrap">
            <select id="filter-account" aria-label="Account">
              ${Object.entries({ all: 'All accounts', ...accountNames })
    .map(([id, name]) => `<option value="${id}" ${transactionFilters.account === id ? 'selected' : ''}>${name}</option>`).join('')}
            </select>${icon('chevronDown')}
          </label>
        </div>
      </div>
      <div id="transaction-results">${transactionResults()}</div>
    </section>`
}

function transactionResults() {
  const { query, type, account } = transactionFilters
  const needle = query.trim().toLowerCase()
  const matching = sortedTransactions(data.transactions).filter(transaction =>
    (type === 'all' || transaction.type === type) &&
    (account === 'all' || transaction.account === account) &&
    [transaction.name, categories[transaction.category].label, accountNames[transaction.account]]
      .some(value => value.toLowerCase().includes(needle)))
  if (!matching.length) return '<p class="empty-state" role="status">No matching transactions.</p>'
  return `<p class="transaction-count" role="status">${matching.length} ${matching.length === 1 ? 'transaction' : 'transactions'}</p>
    <ul class="transaction-list">${matching.map(transaction => transactionRow(transaction, true)).join('')}</ul>`
}

function renderBudgets() {
  const breakdown = expenseBreakdown(monthlyTransactions(data.transactions, selectedMonth))
  const spent = breakdown.reduce((sum, entry) => sum + entry.cents, 0)
  const limits = { ...defaultLimits, ...data.budgets[selectedMonth] }
  const totalLimit = Object.values(limits).reduce((sum, amount) => sum + amount, 0)
  const available = totalLimit - spent

  return `
    <section class="panel budget-summary" aria-label="Monthly budget totals">
      <div><span>Budgeted</span><strong>${money(totalLimit)}</strong></div>
      <div><span>Spent</span><strong>${money(spent)}</strong></div>
      <div><span>${available >= 0 ? 'Remaining' : 'Over budget'}</span>
        <strong class="${available >= 0 ? 'income-text' : 'negative-text'}">${money(Math.abs(available))}</strong></div>
    </section>
    <div class="budget-grid">
      ${expenseCategories.map(category => {
        const entry = breakdown.find(item => item.category === category)
        const limit = limits[category]
        const progress = Math.min(100, (entry.cents / limit) * 100)
        const remaining = limit - entry.cents
        return `
          <section class="panel budget-card">
            <div class="panel-heading">
              <div class="budget-category">
                <span class="category-icon" style="--category-color:${entry.color}">${icon(entry.icon)}</span>
                <h2>${entry.label}</h2>
              </div>
              <button type="button" class="icon-button" data-edit-budget="${category}" aria-label="Edit ${entry.label} budget">
                ${icon('edit')}
              </button>
            </div>
            <div class="budget-spend"><strong>${money(entry.cents)}</strong><span> of ${money(limit)}</span></div>
            <div class="budget-progress" role="progressbar" aria-label="${entry.label} budget used"
              aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(progress)}"
              aria-valuetext="${money(entry.cents)} of ${money(limit)}">
              <span style="--progress:${progress}%; --bar-color:${remaining < 0 ? '#f2a498' : entry.color}"></span>
            </div>
            <p class="${remaining < 0 ? 'negative-text' : ''}">${money(Math.abs(remaining))} ${remaining < 0 ? 'over budget' : 'left'}</p>
          </section>`
      }).join('')}
    </div>`
}

function renderAccounts() {
  const balances = accountBalances(data.transactions, today)
  return `
    <section class="panel accounts-summary">
      <h2>Combined balance</h2>
      <p>${money(balances.reduce((sum, account) => sum + account.cents, 0))}</p>
    </section>
    <div class="account-grid">
      ${balances.map(account => `
        <section class="panel account-card">
          <span class="category-icon" style="--category-color:${account.color}">${icon(account.icon)}</span>
          <h2>${account.name}</h2>
          <p>${money(account.cents)}</p>
          <a href="#transactions" class="text-link" data-account-transactions="${account.id}">View transactions</a>
        </section>`).join('')}
    </div>`
}

function setupCharts() {
  const art = document.querySelector('#balance-art')
  const chart = document.querySelector('#flow-chart')
  const tooltip = document.querySelector('#chart-tooltip')
  const series = cashFlow(data.transactions, selectedMonth, selectedRange)
  let focus = -1
  let positions

  function redraw() {
    paintBalanceArt(art)
    positions = paintFlow(chart, series, focus)
  }

  chartObserver = new ResizeObserver(redraw)
  chartObserver.observe(art)
  chartObserver.observe(chart)
  redraw()

  chart.addEventListener('pointermove', event => {
    if (!positions) return
    const x = event.clientX - chart.getBoundingClientRect().left
    const distance = index => Math.abs(positions[index] - x)
    focus = positions.reduce((nearest, _, index) => distance(index) < distance(nearest) ? index : nearest, 0)
    const point = series[focus]
    paintFlow(chart, series, focus)
    tooltip.innerHTML = `<strong>${point.label}</strong><span>Income ${money(point.income)}</span><span>Expenses ${money(point.expense)}</span>`
    tooltip.hidden = false
    tooltip.style.left = `${Math.max(0, Math.min(chart.clientWidth - tooltip.offsetWidth, positions[focus] - tooltip.offsetWidth / 2))}px`
  })
  chart.addEventListener('pointerleave', () => {
    focus = -1
    tooltip.hidden = true
    paintFlow(chart, series)
  })
}

function openEditor(title, content) {
  editorContent.innerHTML = `
    <div class="dialog-heading">
      <h2 id="editor-title">${escape(title)}</h2>
      <button type="button" class="icon-button" data-close-editor aria-label="Close">${icon('close')}</button>
    </div>${content}`
  paintIcons(editorContent)
  if (!editor.open) editor.showModal()
  editor.querySelector('input:not([type="hidden"]), .danger-button')?.focus()
}

function categoryOptions(type, selected) {
  const options = type === 'income' ? incomeCategories : expenseCategories
  return options.map(category => `<option value="${category}" ${category === selected ? 'selected' : ''}>${categories[category].label}</option>`).join('')
}

function openTransaction(transaction) {
  const { id = '', name = '', type = 'expense', cents, category = 'food', account = 'checking' } = transaction ?? {}
  const defaultDate = ['overview', 'budgets'].includes(page) && selectedMonth !== currentMonth
    ? selectedMonth + '-' + daysInMonth(selectedMonth) : today

  openEditor(id ? 'Edit transaction' : 'Add transaction', `
    <form id="transaction-form">
      <input type="hidden" name="id" value="${escape(id)}">
      <label>Description<input name="name" required maxlength="90" placeholder="e.g. Groceries" value="${escape(name)}"></label>
      <div class="field-row">
        <label>Amount (USD)<input name="amount" required inputmode="decimal"
          placeholder="0.00" value="${cents === undefined ? '' : (cents / 100).toFixed(2)}"></label>
        <label>Type<select name="type">
          <option value="expense" ${type === 'expense' ? 'selected' : ''}>Expense</option>
          <option value="income" ${type === 'income' ? 'selected' : ''}>Income</option>
        </select></label>
      </div>
      <div class="field-row">
        <label>Category<select name="category">${categoryOptions(type, category)}</select></label>
        <label>Account<select name="account">${accounts.map(item => `<option value="${item.id}" ${item.id === account ? 'selected' : ''}>${item.name}</option>`).join('')}</select></label>
      </div>
      <label>Date<input type="date" name="date" required max="${today}" value="${transaction?.date ?? defaultDate}"></label>
      <p class="form-error" role="alert" hidden></p>
      <div class="dialog-actions">
        ${id ? `<button type="button" class="button text-danger" data-delete-transaction="${escape(id)}">Delete</button>` : ''}
        <button type="button" class="button secondary" data-close-editor>Cancel</button>
        <button type="submit" class="button primary">${id ? 'Save changes' : 'Add transaction'}</button>
      </div>
    </form>`)
}

function openBudget(category) {
  const limit = data.budgets[selectedMonth]?.[category] ?? defaultLimits[category]
  openEditor(`Edit ${categories[category].label.toLowerCase()} budget`, `
    <form id="budget-form">
      <input type="hidden" name="category" value="${category}">
      <input type="hidden" name="month" value="${selectedMonth}">
      <p class="dialog-description">${monthLabel(selectedMonth)}</p>
      <label>Monthly limit (USD)<input name="amount" required inputmode="decimal" value="${(limit / 100).toFixed(2)}"></label>
      <p class="form-error" role="alert" hidden></p>
      <div class="dialog-actions">
        <button type="button" class="button secondary" data-close-editor>Cancel</button>
        <button type="submit" class="button primary">Save budget</button>
      </div>
    </form>`)
}

function showError(form, message) {
  const error = form.querySelector('.form-error')
  error.textContent = message
  error.hidden = false
}

function notify(message) {
  toast.textContent = message
  toast.hidden = false
  window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => { toast.hidden = true }, 3500)
}

function saveTransaction(form) {
  const { id, name, amount, type, category, account, date } = Object.fromEntries(new FormData(form))
  const cents = parseCents(amount)
  if (!name.trim()) return showError(form, 'Enter a transaction description.')
  if (cents === null) return showError(form, 'Enter a positive amount with up to two decimal places.')
  if (!isDateKey(date) || date > today) return showError(form, 'Enter a date on or before today.')
  const transactionId = id || Array.from(crypto.getRandomValues(new Uint8Array(16)), byte =>
    byte.toString(16).padStart(2, '0')).join('')
  const transaction = { id: transactionId, name: name.trim(), cents, type, category, account, date }
  const saved = commit(latest => {
    if (id && !latest.transactions.some(entry => entry.id === id)) throw new Error('Transaction was removed')
    const transactions = id
      ? latest.transactions.map(entry => entry.id === id ? transaction : entry)
      : [transaction, ...latest.transactions]
    return { ...latest, transactions }
  })
  if (!saved) return showError(form, 'This transaction could not be saved. Check that browser storage is available and try again.')
  editor.close()
  notify(id ? 'Transaction updated' : 'Transaction added')
}

function saveBudget(form) {
  const { category, month, amount } = Object.fromEntries(new FormData(form))
  const cents = parseCents(amount)
  if (cents === null) return showError(form, 'Enter a positive amount with up to two decimal places.')
  const saved = commit(latest => ({
    ...latest,
    budgets: { ...latest.budgets, [month]: { ...latest.budgets[month], [category]: cents } },
  }))
  if (!saved) return showError(form, 'This budget could not be saved. Check that browser storage is available and try again.')
  editor.close()
  notify('Budget updated')
}

document.querySelector('#current-date').textContent = new Intl.DateTimeFormat('en-US', {
  weekday: 'long', month: 'long', day: 'numeric',
}).format(new Date())

pageTitle.tabIndex = -1
document.querySelector('.skip-link').addEventListener('click', event => {
  event.preventDefault()
  document.querySelector('#main').focus()
})
document.querySelector('#add-transaction').addEventListener('click', () => openTransaction())
monthFilter.addEventListener('change', () => {
  selectedMonth = monthFilter.value
  render()
})
window.addEventListener('hashchange', setPage)
window.addEventListener('storage', event => {
  if (event.key !== storageKey && event.key !== null) return
  data = loadLedger()
  render()
})

pageContent.addEventListener('click', event => {
  const control = event.target.closest('button, a')
  if (!control) return
  const { range, editTransaction, editBudget, action, accountTransactions } = control.dataset
  if (range) {
    selectedRange = range
    render()
    pageContent.querySelector(`[data-range="${range}"]`).focus()
  }
  if (editTransaction) {
    const transaction = data.transactions.find(entry => entry.id === editTransaction)
    if (transaction) openTransaction(transaction)
  }
  if (editBudget) openBudget(editBudget)
  if (action === 'toggle-balance') {
    showBalance = !showBalance
    render()
    pageContent.querySelector('[data-action="toggle-balance"]').focus()
  }
  if (accountTransactions || control.hasAttribute('data-reset-filters')) {
    Object.assign(transactionFilters, { query: '', type: 'all', account: accountTransactions ?? 'all' })
  }
})

function updateTransactionResults() {
  const results = document.querySelector('#transaction-results')
  results.innerHTML = transactionResults()
  paintIcons(results)
}

pageContent.addEventListener('input', event => {
  if (event.target.id !== 'search-transactions') return
  transactionFilters.query = event.target.value
  updateTransactionResults()
})
pageContent.addEventListener('change', event => {
  if (event.target.id === 'filter-type') transactionFilters.type = event.target.value
  else if (event.target.id === 'filter-account') transactionFilters.account = event.target.value
  else return
  updateTransactionResults()
})

editor.addEventListener('change', event => {
  const form = event.target.closest('#transaction-form')
  if (form && event.target.name === 'type') {
    form.elements.category.innerHTML = categoryOptions(event.target.value)
  }
})
editor.addEventListener('submit', event => {
  event.preventDefault()
  if (event.target.id === 'transaction-form') saveTransaction(event.target)
  if (event.target.id === 'budget-form') saveBudget(event.target)
})
editor.addEventListener('click', event => {
  const control = event.target.closest('button')
  if (!control) return
  if (control.hasAttribute('data-close-editor')) editor.close()
  const { deleteTransaction, confirmDelete, cancelDelete } = control.dataset
  if (deleteTransaction) {
    const transaction = data.transactions.find(entry => entry.id === deleteTransaction)
    if (!transaction) return
    openEditor('Delete transaction?', `
      <p class="dialog-description">${escape(transaction.name)} will be removed from the ledger.</p>
      <div class="dialog-actions">
        <button type="button" class="button secondary" data-cancel-delete="${escape(deleteTransaction)}">Cancel</button>
        <button type="button" class="button danger-button" data-confirm-delete="${escape(deleteTransaction)}">Delete transaction</button>
      </div>`)
    editor.querySelector('[data-cancel-delete]').focus()
  }
  if (cancelDelete) {
    const transaction = data.transactions.find(entry => entry.id === cancelDelete)
    if (transaction) openTransaction(transaction)
    else editor.close()
  }
  if (confirmDelete) {
    const saved = commit(latest => ({
      ...latest,
      transactions: latest.transactions.filter(transaction => transaction.id !== confirmDelete),
    }))
    if (!saved) return notify('This transaction could not be deleted')
    editor.close()
    notify('Transaction deleted')
  }
})

render()
