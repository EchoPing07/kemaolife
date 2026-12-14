package model

// 图书馆共享 DTO（docs/contract.md §7.8），三端共用；不含会话 Cookie 与读者个人资料（P1 / P2 / P6）。

// LibraryBranchOption 是一个馆藏地代码与名称选项（api-docs/008 §4.2）。
type LibraryBranchOption struct {
	ID   string `json:"id"`
	Name string `json:"name"`
}

// LibraryHotKeyword 是一条近一月热门检索词及查询次数。
type LibraryHotKeyword struct {
	Keyword string `json:"keyword"`
	Count   int    `json:"count"`
}

// LibraryBookSummary 是公开书目检索结果中的单条书目概要。
type LibraryBookSummary struct {
	Refcode         string `json:"refcode"`
	DocType         string `json:"docType,omitempty"`
	Title           string `json:"title"`
	CallNo          string `json:"callNo,omitempty"`
	Author          string `json:"author,omitempty"`
	Publisher       string `json:"publisher,omitempty"`
	PubYear         string `json:"pubYear,omitempty"`
	ISBN            string `json:"isbn,omitempty"`
	TotalCopies     int    `json:"totalCopies"`
	AvailableCopies int    `json:"availableCopies"`
}

// LibrarySearchResult 是公开书目检索分页结果（空结果返回 totalPages=0, items=[]）。
type LibrarySearchResult struct {
	Keyword       string               `json:"keyword"`
	Field         string               `json:"field"`
	AvailableOnly bool                 `json:"availableOnly"`
	BranchID      string               `json:"branchId,omitempty"`
	Page          int                  `json:"page"`
	TotalPages    int                  `json:"totalPages"`
	PageSize      int                  `json:"pageSize"`
	Items         []LibraryBookSummary `json:"items"`
}

// LibraryHolding 是一册馆藏复本明细。
type LibraryHolding struct {
	Barcode     string `json:"barcode"`
	CallNo      string `json:"callNo"`
	BranchName  string `json:"branchName"`
	ShelfNo     string `json:"shelfNo,omitempty"`
	MagazineNo  string `json:"magazineNo,omitempty"`
	State       string `json:"state"`
	Circulation string `json:"circulation"`
	DocType     string `json:"docType,omitempty"`
	Available   bool   `json:"available"`
}

// LibraryBookDetail 是书目详情及全部分馆馆藏复本。
type LibraryBookDetail struct {
	Refcode         string           `json:"refcode"`
	DocType         string           `json:"docType,omitempty"`
	Views           int              `json:"views"`
	Title           string           `json:"title"`
	Author          string           `json:"author,omitempty"`
	PersonalAuthor  string           `json:"personalAuthor,omitempty"`
	Publisher       string           `json:"publisher,omitempty"`
	PubYear         string           `json:"pubYear,omitempty"`
	ISBN            string           `json:"isbn,omitempty"`
	Price           string           `json:"price,omitempty"`
	PhysicalDesc    string           `json:"physicalDesc,omitempty"`
	Subject         string           `json:"subject,omitempty"`
	ClassNo         string           `json:"classNo,omitempty"`
	Summary         string           `json:"summary,omitempty"`
	CallNo          string           `json:"callNo,omitempty"`
	RatingVotes     int              `json:"ratingVotes"`
	TotalCopies     int              `json:"totalCopies"`
	AvailableCopies int              `json:"availableCopies"`
	Holdings        []LibraryHolding `json:"holdings"`
}

// LibraryLoan 是一条当前在借记录。
//
// DaysRemaining 与 Overdue 为可选衍生字段，由 core/library.QueryLoans 按本地时区
// 基于注入时钟计算（零值/缺失不影响旧客户端解析）。
type LibraryLoan struct {
	RenewRefcode  string `json:"renewRefcode"`
	BookRefcode   string `json:"bookRefcode,omitempty"`
	Barcode       string `json:"barcode"`
	Title         string `json:"title"`
	Author        string `json:"author,omitempty"`
	BorrowDate    string `json:"borrowDate"`
	DueDate       string `json:"dueDate"`
	RenewCount    int    `json:"renewCount"`
	Renewable     bool   `json:"renewable"`
	DaysRemaining *int   `json:"daysRemaining,omitempty"`
	Overdue       bool   `json:"overdue,omitempty"`
}

// LibraryBorrowHistoryItem 是一条借阅历史记录。
type LibraryBorrowHistoryItem struct {
	BookRefcode string `json:"bookRefcode,omitempty"`
	Barcode     string `json:"barcode"`
	Title       string `json:"title"`
	Author      string `json:"author,omitempty"`
	BorrowDate  string `json:"borrowDate"`
	ReturnDate  string `json:"returnDate,omitempty"`
	BranchName  string `json:"branchName,omitempty"`
}

// LibraryLoansReport 是借阅缓存报告（当前在借 + 借阅历史）。
type LibraryLoansReport struct {
	SyncedAt     string                     `json:"syncedAt"`
	LoanCount    int                        `json:"loanCount"`
	HistoryCount int                        `json:"historyCount"`
	Loans        []LibraryLoan              `json:"loans"`
	History      []LibraryBorrowHistoryItem `json:"history"`
}

// LibraryShelfItem 是个人书架内的一条收藏书目。
type LibraryShelfItem struct {
	ItemID      string `json:"itemId"`
	BookRefcode string `json:"bookRefcode"`
	Title       string `json:"title"`
	Author      string `json:"author,omitempty"`
	Publisher   string `json:"publisher,omitempty"`
	PubYear     string `json:"pubYear,omitempty"`
	CallNo      string `json:"callNo,omitempty"`
}

// LibraryShelf 是一个个人书架及其架内书目。
type LibraryShelf struct {
	ID        string             `json:"id"`
	Name      string             `json:"name"`
	BookCount int                `json:"bookCount"`
	CreatedAt string             `json:"createdAt,omitempty"`
	Remark    string             `json:"remark,omitempty"`
	Items     []LibraryShelfItem `json:"items"`
}

// LibraryShelvesReport 是个人书架缓存报告。
type LibraryShelvesReport struct {
	SyncedAt   string         `json:"syncedAt"`
	ShelfCount int            `json:"shelfCount"`
	Shelves    []LibraryShelf `json:"shelves"`
}

// LibrarySyncResult 是一次图书馆同步的产出摘要；不含 Cookie 与读者资料。
type LibrarySyncResult struct {
	SyncedAt       string `json:"syncedAt"`
	LoanCount      int    `json:"loanCount"`
	HistoryCount   int    `json:"historyCount"`
	ShelfCount     int    `json:"shelfCount"`
	ShelfBookCount int    `json:"shelfBookCount"`
}

// LibraryActionResult 是续借或书架写操作的结果摘要。
type LibraryActionResult struct {
	OK       bool   `json:"ok"`
	Action   string `json:"action"`
	Message  string `json:"message"`
	SyncedAt string `json:"syncedAt,omitempty"`
}
