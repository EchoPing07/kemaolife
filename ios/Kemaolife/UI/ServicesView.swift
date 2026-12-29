import SwiftUI
import UIKit

struct ServicesView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        NavigationStack {
            List {
                Section {
                    NavigationLink {
                        GradesView()
                    } label: {
                        ServiceRow(title: "课程成绩", subtitle: gradesSubtitle, systemImage: "graduationcap")
                    }
                    NavigationLink {
                        ClassroomView()
                    } label: {
                        ServiceRow(title: "空教室", subtitle: classroomSubtitle, systemImage: "building.2")
                    }
                    NavigationLink {
                        TenSkillsView()
                    } label: {
                        ServiceRow(title: "十项全能", subtitle: tenSkillsSubtitle, systemImage: "trophy")
                    }
                } header: {
                    ListSectionHeader(title: "教务")
                }
                Section {
                    NavigationLink {
                        LibrarySearchView()
                    } label: {
                        ServiceRow(title: "馆藏找书", subtitle: "按书名检索公开馆藏", systemImage: "magnifyingglass")
                    }
                    NavigationLink {
                        LibraryLoansView()
                    } label: {
                        ServiceRow(title: "馆藏借阅", subtitle: loansSubtitle, systemImage: "books.vertical")
                    }
                    NavigationLink {
                        LibraryShelvesView()
                    } label: {
                        ServiceRow(title: "个人书架", subtitle: shelvesSubtitle, systemImage: "bookmark")
                    }
                } header: {
                    ListSectionHeader(title: "图书馆")
                }
                Section {
                    Button {
                        PickupOpener.openTaobao()
                    } label: {
                        pickupRow(title: "淘宝身份码", subtitle: "打开淘宝取件页")
                    }
                    .foregroundStyle(.primary)
                    Button {
                        PickupOpener.openPinduoduo()
                    } label: {
                        pickupRow(title: "拼多多身份码", subtitle: "打开拼多多取件页")
                    }
                    .foregroundStyle(.primary)
                } header: {
                    ListSectionHeader(title: "快递取件")
                }
                Section {
                    NavigationLink {
                        NfcListView()
                    } label: {
                        ServiceRow(
                            title: "碰一碰标签",
                            subtitle: model.nfcTags.isEmpty ? "保存标签后可在这里打开" : "已保存 \(model.nfcTags.count) 个标签",
                            systemImage: "wave.3.right"
                        )
                    }
                } header: {
                    ListSectionHeader(title: "NFC")
                }
            }
            .navigationTitle("服务")
            .task { await model.loadServiceSummaries() }
        }
    }

    private var gradesSubtitle: String {
        if let grades = model.grades {
            return String(format: "GPA %.2f · %.1f 学分 · %d 门", grades.gpa, grades.totalCredits, grades.courseCount)
        }
        return model.credentials.hasEducation ? "查看全学期成绩与绩点" : "需先填写教务账号"
    }

    private var classroomSubtitle: String {
        model.credentials.hasEducation ? "按校区、楼栋和节次查询" : "需先填写教务账号"
    }

    private var tenSkillsSubtitle: String {
        if !model.tenSkillsSummary.isEmpty { return model.tenSkillsSummary }
        return model.credentials.hasEducation ? "查看五育积分与达标情况" : "需先填写教务账号"
    }

    private var loansSubtitle: String {
        if model.credentials.libraryUser.isEmpty { return "需先填写图书馆账号" }
        if model.libraryLoans.isEmpty { return "查看当前在借与续借" }
        return "当前在借 \(model.libraryLoans.count) 本"
    }

    private var shelvesSubtitle: String {
        if model.credentials.libraryUser.isEmpty { return "需先填写图书馆账号" }
        if model.libraryShelves.isEmpty { return "管理个人收藏书架" }
        let books = model.libraryShelves.reduce(0) { $0 + $1.bookCount }
        return "\(model.libraryShelves.count) 个书架 · \(books) 本"
    }

    private func pickupRow(title: String, subtitle: String) -> some View {
        HStack {
            ServiceRow(title: title, subtitle: subtitle, systemImage: "qrcode")
            Spacer()
            Image(systemName: "arrow.up.forward")
                .font(.footnote.weight(.semibold))
                .foregroundStyle(.tertiary)
        }
    }
}

enum PickupOpener {
    static func openTaobao() {
        open(candidates: [
            "taobao://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
            "tbopen://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
            "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true",
        ])
    }

    static func openPinduoduo() {
        open(candidates: [
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
            "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
        ])
    }

    static func open(candidates: [String]) {
        for item in candidates {
            if let url = URL(string: item), UIApplication.shared.canOpenURL(url) {
                UIApplication.shared.open(url)
                return
            }
        }
        if let last = candidates.last, let url = URL(string: last) {
            UIApplication.shared.open(url)
        }
    }
}
