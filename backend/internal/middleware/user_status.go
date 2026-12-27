package middleware

import (
	"time"

	"gorm.io/gorm"
)

// UserDB permite revisar en cada petición si el usuario sigue habilitado.
var UserDB *gorm.DB

func userAllowed(id any) bool {
	if UserDB == nil {
		return true
	}
	var n int64
	err := UserDB.Table("users").
		Where("id = ? AND deleted_at IS NULL AND is_active = ? AND (exp_date IS NULL OR exp_date > ?)", id, true, time.Now()).
		Count(&n).Error
	return err != nil || n > 0
}
