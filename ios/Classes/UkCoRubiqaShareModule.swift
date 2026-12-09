//
//  UkCoRubiqaShareModule.swift
//  uk.co.rubiqa.share
//
//  The system share sheet for Titanium: hands a file (a video, an image, a PDF) to whatever the user picks, such as
//  WhatsApp, Mail, Messages or AirDrop. The file goes straight from the device: nothing passes through the app's own
//  server. The Android half has the same JavaScript API.
//
//  share({path, fileName, mimeType, title, subject, text, exclude}, callback) → {success, completed, cancelled,
//  activity} | {success: false, error}
//    path      the file: a Ti.Filesystem.File's nativePath, or a plain path
//    fileName  the name it arrives with, and the one the sheet shows at the top ("Fred Bloggs - Batting.mp4"). The
//              file's own extension is added if this doesn't end with it. Characters files can't have are left out. The file
//              isn't copied: it's shared through a hard link (a second name for the same file) in the temporary
//              folder, removed once the sheet closes
//    subject   the subject line, for Mail and other apps that have one
//    text      a short message, for Mail and Messages only (elsewhere, such as Save to Files, it would arrive as a
//              separate text file)
//    exclude   Apple's own actions to leave out, by the names in activityTypes below. Other apps' share extensions
//              can't be removed: the user manages those with Edit Actions in the sheet
//  title and mimeType are for Android: iOS has no title on its share sheet and works the type out from the file.
//  The callback comes once the sheet closes: completed says whether something was done with the file
//

import TitaniumKit
import UIKit

@objc(UkCoRubiqaShareModule)
class UkCoRubiqaShareModule: TiModule {

    //Apple's actions that exclude can name
    private static let activityTypes: [String: UIActivity.ActivityType] = [
        "saveVideo": .saveToCameraRoll,     //Save Video / Save Image, to the Photos library
        "print": .print,
        "assignToContact": .assignToContact,
        "addToReadingList": .addToReadingList,
        "copy": .copyToPasteboard,
        "markup": .markupAsPDF,
        "books": .openInIBooks,
        "airDrop": .airDrop,
        "message": .message,
        "mail": .mail,
    ]

    //The guid in manifest
    func moduleGUID() -> String {
        return "d03c02dd-d74e-4794-8f4c-e6923ad96fb1"
    }//func

    override func moduleId() -> String! {
        return "uk.co.rubiqa.share"
    }//func

    // MARK: - JavaScript API

    @objc(share:)
    func share(arguments: [Any]?) {

        let params = (arguments?.first as? [String: Any]) ?? [:]
        let callback = arguments?.last as? KrollCallback

        guard let path = params["path"] as? String, !path.isEmpty else {
            reply(callback, ["success": false, "error": "No file to share"])
            return
        }//guard

        let url = fileURL(path)

        guard FileManager.default.fileExists(atPath: url.path) else {
            reply(callback, ["success": false, "error": "The file isn't there"])
            return
        }//guard

        //Under its new name, if it has one
        let named = namedLink(to: url, fileName: (params["fileName"] as? String) ?? "")
        let shared = named ?? url

        var items: [Any] = [ShareFileItem(url: shared, subject: (params["subject"] as? String) ?? "")]

        if let text = params["text"] as? String, !text.isEmpty {
            items.append(ShareTextItem(text: text))
        }//if

        DispatchQueue.main.async {

            guard let presenter = self.topViewController() else {
                self.reply(callback, ["success": false, "error": "No screen to show the share sheet on"])
                return
            }//guard

            let sheet = UIActivityViewController(activityItems: items, applicationActivities: nil)

            sheet.excludedActivityTypes = ((params["exclude"] as? [String]) ?? []).compactMap { UkCoRubiqaShareModule.activityTypes[$0] }

            sheet.completionWithItemsHandler = { activityType, completed, _, error in
                if let named = named {
                    try? FileManager.default.removeItem(at: named.deletingLastPathComponent())
                }//if
                var result: [String: Any] = [
                    "success": (nil == error),
                    "completed": completed,
                    "cancelled": (!completed && nil == error),
                    "activity": activityType?.rawValue ?? "",
                ]
                if let error = error {
                    result["error"] = error.localizedDescription
                }//if
                self.reply(callback, result)
            }//completion

            //iPad shows the sheet as a popover, which needs something to point at: the bottom middle of the screen
            if let popover = sheet.popoverPresentationController {
                popover.sourceView = presenter.view
                popover.sourceRect = CGRect(x: presenter.view.bounds.midX, y: presenter.view.bounds.maxY - 1, width: 1, height: 1)
                popover.permittedArrowDirections = []
            }//if

            presenter.present(sheet, animated: true)

        }//async

    }//func

    // MARK: - Helpers

    //A nativePath (file:///…) or a plain path
    private func fileURL(_ path: String) -> URL {

        if path.hasPrefix("file://"), let url = URL(string: path) {
            return url
        }//if

        return URL(fileURLWithPath: path)

    }//func

    //A hard link to the file, named fileName, in a folder of its own in the temporary folder. nil (share the file as
    //it is) with no fileName, or if the link can't be made
    private func namedLink(to url: URL, fileName: String) -> URL? {

        var name = fileName.components(separatedBy: CharacterSet(charactersIn: "/\\:*?\"<>|").union(.controlCharacters)).joined()
        name = name.trimmingCharacters(in: .whitespacesAndNewlines)

        if name.isEmpty {
            return nil
        }//if

        //The file's own extension, unless it's there already (a full stop alone doesn't count: "J. Smith - Batting")
        if !url.pathExtension.isEmpty && !name.lowercased().hasSuffix("." + url.pathExtension.lowercased()) {
            name += "." + url.pathExtension
        }//if

        let folder = FileManager.default.temporaryDirectory
            .appendingPathComponent("ii-share", isDirectory: true)
            .appendingPathComponent(UUID().uuidString, isDirectory: true)
        let link = folder.appendingPathComponent(name)

        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try FileManager.default.linkItem(at: url, to: link)
            return link
        } catch {
            try? FileManager.default.removeItem(at: folder)
            return nil
        }//do

    }//func

    //The screen on top: the window's root, then whatever it's presenting, and so on up
    private func topViewController() -> UIViewController? {

        let scene = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }

        var controller = scene?.windows.first { $0.isKeyWindow }?.rootViewController

        while let presented = controller?.presentedViewController, !presented.isBeingDismissed {
            controller = presented
        }//while

        return controller

    }//func

    private func reply(_ callback: KrollCallback?, _ result: [String: Any]) {
        callback?.call([result], thisObject: self)
    }//func

}//class

//The file, with a subject line for the apps that use one (Mail)
private class ShareFileItem: NSObject, UIActivityItemSource {

    let url: URL
    let subject: String

    init(url: URL, subject: String) {
        self.url = url
        self.subject = subject
    }//init

    func activityViewControllerPlaceholderItem(_ activityViewController: UIActivityViewController) -> Any {
        return url
    }//func

    func activityViewController(_ activityViewController: UIActivityViewController, itemForActivityType activityType: UIActivity.ActivityType?) -> Any? {
        return url
    }//func

    func activityViewController(_ activityViewController: UIActivityViewController, subjectForActivityType activityType: UIActivity.ActivityType?) -> String {
        return subject
    }//func

}//class

//The message, only for Mail and Messages: elsewhere (Save to Files, AirDrop, other apps) it would turn up as a separate
//text file or a second message
private class ShareTextItem: NSObject, UIActivityItemSource {

    let text: String

    init(text: String) {
        self.text = text
    }//init

    func activityViewControllerPlaceholderItem(_ activityViewController: UIActivityViewController) -> Any {
        return text
    }//func

    func activityViewController(_ activityViewController: UIActivityViewController, itemForActivityType activityType: UIActivity.ActivityType?) -> Any? {
        return ([.mail, .message] as [UIActivity.ActivityType]).contains(activityType ?? .print) ? text : nil
    }//func

}//class
