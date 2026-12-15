// =====================================================================
// TV3 (NguyenCuong) - Script Editor JavaScript cho Astah Professional
// Mục đích: Tự động tạo 10 ER Entity trong Astah ER Model từ init_schema.sql
// Cách chạy trong Astah Professional:
//   1. Mở Astah Professional -> [Tools] -> [Script Editor]
//   2. Chọn ngôn ngữ JavaScript ở góc trên bên phải
//   3. Dán toàn bộ code dưới đây vào ô trên -> bấm [Action] -> [Go]
//   4. Trong cây Structure Tree sẽ xuất hiện ER Model -> tạo ER Diagram mới
//      và kéo 10 entity vào để bổ sung thuộc tính / mối quan hệ.
// =====================================================================

var entities = [
    'Users (Tai khoan)',                 'users',
    'Apartments (Can ho)',               'apartments',
    'Households (So ho khau)',           'households',
    'Residents (Cu dan)',                'residents',
    'DemographicChanges (Bien dong NK)', 'demographic_changes',
    'FeePeriods (Ky thu phi)',           'fee_periods',
    'FeeTypes (Danh muc loai phi)',      'fee_types',
    'Bills (Hoa don thu phi)',           'bills',
    'BillDetails (Chi tiet hoa don)',    'bill_details',
    'PaymentReceipts (Bien lai thu)',    'payment_receipts'
];

run();

function run() {
    var editor = astah.getModelEditorFactory().getERModelEditor();
    var erModel = getOrCreateERModel(editor);
    var erSchema = erModel.getSchemata()[0];

    with (new JavaImporter(com.change_vision.jude.api.inf.editor)) {
        for (var i = 0; i < entities.length; i += 2) {
            var logicalName = entities[i];
            var physicalName = entities[i + 1];
            try {
                TransactionManager.beginTransaction();
                editor.createEREntity(erSchema, logicalName, physicalName);
                print('Created EREntity: ' + logicalName + ' (' + physicalName + ')');
                TransactionManager.endTransaction();
            } catch (e) {
                TransactionManager.abortTransaction();
                print('Skipped/Error: ' + physicalName + ' -> ' + e);
            }
        }
    }
}

function getOrCreateERModel(editor) {
    with (new JavaImporter(com.change_vision.jude.api.inf.model, com.change_vision.jude.api.inf.editor)) {
        var elements = astah.findElements(IERModel.class);
        if (elements.length > 0) {
            return elements[0];
        }
        TransactionManager.beginTransaction();
        var erModel = editor.createERModel(astah.getProject(), 'BlueMoon ER Model');
        TransactionManager.endTransaction();
        return erModel;
    }
}
