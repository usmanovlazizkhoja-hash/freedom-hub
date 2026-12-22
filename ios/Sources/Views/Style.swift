import SwiftUI

extension Color {
    init(hex: String) {
        let value = UInt32(hex, radix: 16) ?? 0x475569
        self.init(red: Double(value >> 16 & 0xFF) / 255, green: Double(value >> 8 & 0xFF) / 255,
                  blue: Double(value & 0xFF) / 255)
    }
}

/// The icon that the site itself shows in browsers, or our own tile with a letter.
struct ServiceTile: View {
    let service: Service
    @Environment(Icons.self) private var icons
    @ScaledMetric private var size: CGFloat

    init(_ service: Service, size: CGFloat = 52) {
        self.service = service
        _size = ScaledMetric(wrappedValue: size)
    }

    var body: some View {
        let icon = icons.images[service.id]
        let shape = RoundedRectangle(cornerRadius: size * 0.28, style: .continuous)
        shape
            .fill(icon == nil ? AnyShapeStyle(Color(hex: service.color).gradient) : AnyShapeStyle(.white))
            .frame(width: size, height: size)
            .overlay {
                if let icon {
                    Image(uiImage: icon).resizable().scaledToFit()
                } else {
                    Text(service.name.prefix(1).uppercased())
                        .font(.system(size: size * 0.46, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                }
            }
            .clipShape(shape)
            .accessibilityHidden(true)
    }
}

struct Card: ViewModifier {
    func body(content: Content) -> some View {
        content
            .padding(14)
            .background(Color(.surface), in: .rect(cornerRadius: 18))
    }
}

extension View {
    func card() -> some View { modifier(Card()) }

    func screen() -> some View {
        scrollContentBackground(.hidden)
            .background(Color(.background).ignoresSafeArea())
    }
}
