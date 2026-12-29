import SwiftUI

struct LibrarySearchView: View {
    @EnvironmentObject var model: AppModel
    @State private var keyword = ""
    @State private var searched = false

    var body: some View {
        List {
            if searched && model.libraryBooks.isEmpty {
                ContentUnavailableView.search(text: keyword)
            } else {
                ForEach(model.libraryBooks) { book in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(book.title)
                        Text("\(book.author) · \(book.callNo)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text("可借 \(book.availableCopies)/\(book.totalCopies)")
                            .font(.caption)
                            .foregroundStyle(book.availableCopies > 0 ? Color.secondary : Color.orange)
                    }
                    .padding(.vertical, 2)
                }
            }
        }
        .navigationTitle("馆藏找书")
        .serviceDestination()
        .searchable(text: $keyword, prompt: "检索书名")
        .onSubmit(of: .search) {
            searched = true
            Task { await model.searchLibrary(keyword: keyword) }
        }
        .overlay {
            if !searched {
                ContentUnavailableView("检索馆藏", systemImage: "magnifyingglass", description: Text("输入书名后搜索，无需登录。"))
                    .allowsHitTesting(false)
            }
        }
    }
}

struct LibraryLoansView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        Group {
            if model.credentials.libraryUser.isEmpty {
                ContentUnavailableView {
                    Label("还没有图书馆账号", systemImage: "books.vertical")
                } description: {
                    Text("填写图书馆账号后才能查看在借图书。")
                } actions: {
                    SettingsJumpButton()
                }
            } else if model.libraryLoans.isEmpty {
                ContentUnavailableView("暂无在借图书", systemImage: "books.vertical", description: Text("同步完成后，当前借阅会显示在这里。"))
            } else {
                List(model.libraryLoans) { loan in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(loan.title)
                        if !loan.author.isEmpty {
                            Text(loan.author)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        HStack {
                            Text("应还 \(loan.dueDate)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Spacer()
                            if loan.renewable {
                                Button("续借") { Task { await model.renewLoan(loan) } }
                                    .buttonStyle(.bordered)
                            }
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
        }
        .navigationTitle("馆藏借阅")
        .serviceDestination()
        .refreshable { await model.loadLibraryLoans() }
        .task { await model.loadLibraryLoans() }
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                RefreshToolbarButton(loading: false) {
                    Task { await model.loadLibraryLoans() }
                }
            }
        }
    }
}

struct LibraryShelvesView: View {
    @EnvironmentObject var model: AppModel
    @State private var newName = ""
    @State private var showCreate = false

    var body: some View {
        Group {
            if model.credentials.libraryUser.isEmpty {
                ContentUnavailableView {
                    Label("还没有图书馆账号", systemImage: "bookmark")
                } description: {
                    Text("填写图书馆账号后才能管理个人书架。")
                } actions: {
                    SettingsJumpButton()
                }
            } else if model.libraryShelves.isEmpty {
                ContentUnavailableView {
                    Label("还没有书架", systemImage: "bookmark")
                } description: {
                    Text("新建一个书架后，收藏的书会显示在这里。")
                } actions: {
                    Button("新建书架") { showCreate = true }
                }
            } else {
                List {
                    ForEach(model.libraryShelves) { shelf in
                        Section {
                            if shelf.items.isEmpty {
                                Text("这个书架还是空的")
                                    .foregroundStyle(.secondary)
                            } else {
                                ForEach(shelf.items) { book in
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(book.title)
                                        if !book.author.isEmpty || !book.callNo.isEmpty {
                                            Text([book.author, book.callNo].filter { !$0.isEmpty }.joined(separator: " · "))
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                    }
                                }
                            }
                        } header: {
                            ListSectionHeader(title: "\(shelf.name) · \(shelf.bookCount)")
                        }
                    }
                }
            }
        }
        .navigationTitle("个人书架")
        .serviceDestination()
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    showCreate = true
                } label: {
                    Image(systemName: "plus")
                }
                .disabled(model.credentials.libraryUser.isEmpty)
                .accessibilityLabel("新建书架")
            }
        }
        .refreshable { await model.loadLibraryShelves() }
        .task { await model.loadLibraryShelves() }
        .alert("新建书架", isPresented: $showCreate) {
            TextField("书架名称", text: $newName)
            Button("取消", role: .cancel) { newName = "" }
            Button("创建") {
                let name = newName.trimmingCharacters(in: .whitespacesAndNewlines)
                newName = ""
                guard !name.isEmpty else { return }
                Task { await model.createShelf(name: name) }
            }
        }
    }
}
